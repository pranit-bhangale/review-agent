package com.pranit.agent.workflow.internal;

import com.pranit.agent.agent.model.ExecuteStageInput;
import com.pranit.agent.agent.model.ExecutionReport;
import com.pranit.agent.agent.model.PlanStageInput;
import com.pranit.agent.agent.model.ReviewPlan;
import com.pranit.agent.agent.model.ReviewRequest;
import com.pranit.agent.agent.model.Verdict;
import com.pranit.agent.agent.model.VerdictStageInput;
import com.pranit.agent.datasource.api.DataSourceService;
import com.pranit.agent.datasource.model.DataSourceSession;
import com.pranit.agent.hitl.api.HitlCheckpointStore;
import com.pranit.agent.hitl.api.HitlCoordinator;
import com.pranit.agent.hitl.api.HitlPolicy;
import com.pranit.agent.hitl.exception.CheckpointNotFoundException;
import com.pranit.agent.hitl.model.HitlDecision;
import com.pranit.agent.shared.contract.ReviewAgentStage;
import com.pranit.agent.shared.model.HitlContext;
import com.pranit.agent.shared.model.ReviewOutcome;
import com.pranit.agent.shared.model.ReviewStatus;
import com.pranit.agent.shared.model.ReviewStreamEvent;
import com.pranit.agent.shared.model.RunId;
import com.pranit.agent.shared.model.StageType;
import com.pranit.agent.workflow.api.ReviewOrchestrator;
import com.pranit.agent.workflow.model.WorkflowCheckpoint;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.agent.InteractionRequiredException;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class GraphReviewOrchestrator implements ReviewOrchestrator {

    private static final String AFTER_PLAN_GATE = "after-plan";
    private static final String BEFORE_VERDICT_GATE = "before-verdict";

    private final DataSourceService dataSourceService;
    private final ReviewAgentStage<PlanStageInput, ReviewPlan> planAgent;
    private final ReviewAgentStage<ExecuteStageInput, ExecutionReport> executeAgent;
    private final ReviewAgentStage<VerdictStageInput, Verdict> verdictAgent;
    private final HitlCoordinator hitlCoordinator;
    private final HitlCheckpointStore<WorkflowCheckpoint> checkpointStore;

    @Override
    public ReviewOutcome<Verdict> startReview(ReviewRequest request, Consumer<ReviewStreamEvent> eventSink) {
        Objects.requireNonNull(request, "request must not be null");
        RunId runId = Objects.requireNonNull(request.runId(), "request.runId must not be null");
        DataSourceSession session = dataSourceService.requireSession(request.dataSourceId());
        List<ReviewOutcome.StageMetric> metrics = new CopyOnWriteArrayList<>();
        AtomicReference<@Nullable ReviewPlan> planRef = new AtomicReference<>();
        Node<ReviewRequest, ReviewPlan> planNode = Node.builder("plan")
                .inputType(ReviewRequest.class)
                .outputType(ReviewPlan.class)
                .action(req -> {
                    Instant started = Instant.now();
                    emitEvent(eventSink, runId, ReviewStreamEvent.EventType.STAGE_STARTED, StageType.PLAN, "Generating review plan", null);
                    ReviewPlan plan = planAgent.execute(PlanStageInput.builder()
                            .request(req)
                            .session(session)
                            .eventSink(eventSink)
                            .build());
                    planRef.set(plan);
                    Instant finished = Instant.now();
                    metrics.add(metric(StageType.PLAN, started, finished));
                    emitEvent(eventSink, runId, ReviewStreamEvent.EventType.STAGE_COMPLETED, StageType.PLAN, "Review plan generated", plan);
                    HitlContext hitlContext = HitlContext.builder()
                            .runId(runId)
                            .stage(StageType.PLAN)
                            .gateId(AFTER_PLAN_GATE)
                            .detail("Review and approve plan before execution")
                            .build();
                    Optional<HitlPolicy> triggered = hitlCoordinator.findTriggeredPolicy(hitlContext, plan);
                    if (triggered.isPresent()) {
                        String gateId = triggered.get().gateId();
                        checkpointStore.save(runId, WorkflowCheckpoint.builder()
                                .request(req)
                                .pausedAfterStage(StageType.PLAN)
                                .gateId(gateId)
                                .plan(plan)
                                .build());
                        throw new InteractionRequiredException(plan, toAgentRunId(runId), gateId);
                    }
                    return plan;
                })
                .build();
        Node<ReviewPlan, ExecutionReport> executeNode = buildExecuteNode(request, session, null, metrics, eventSink);
        Node<ExecutionReport, Verdict> verdictNode = buildVerdictNode(request, planRef, metrics, eventSink);
        Graph<ReviewRequest, Verdict> graph = Graph.sequence(planNode)
                .then(executeNode)
                .then(verdictNode)
                .build();
        GraphAgent<ReviewRequest, Verdict> agent = GraphAgent.builder(graph)
                .name("review-agent")
                .description("Sequential Plan -> Execute -> Verdict review agent")
                .build();
        try {
            Verdict verdict = agent.result(request, toAgentRunId(runId)).output();
            return ReviewOutcome.<Verdict>builder()
                    .runId(runId)
                    .lastStage(StageType.VERDICT)
                    .status(ReviewStatus.COMPLETED)
                    .payload(verdict)
                    .metrics(metrics)
                    .message("Review completed")
                    .build();
        } catch (RuntimeException ex) {
            return handleFailure(runId, StageType.PLAN, ex, metrics, eventSink);
        }
    }

    @Override
    public ReviewOutcome<Verdict> resumeReview(
            RunId runId, HitlDecision<ReviewPlan> decision, Consumer<ReviewStreamEvent> eventSink
    ) {
        Objects.requireNonNull(runId, "runId must not be null");
        Objects.requireNonNull(decision, "decision must not be null");
        WorkflowCheckpoint checkpoint = checkpointStore.find(runId)
                .orElseThrow(() -> new CheckpointNotFoundException(runId.value()));
        if (decision.action() == HitlDecision.Action.REJECT) {
            checkpointStore.delete(runId);
            String reason = (decision.feedback() == null || decision.feedback().isBlank())
                    ? "Rejected by human reviewer" : decision.feedback();
            emitEvent(eventSink, runId, ReviewStreamEvent.EventType.DONE, StageType.HITL, reason, null);
            return ReviewOutcome.<Verdict>builder()
                    .runId(runId)
                    .lastStage(StageType.HITL)
                    .status(ReviewStatus.REJECTED)
                    .metrics(List.of())
                    .message(reason)
                    .build();
        }
        ReviewRequest request = checkpoint.request();
        DataSourceSession session = dataSourceService.requireSession(request.dataSourceId());
        ReviewPlan approvedPlan = hitlCoordinator.resolvePayload(checkpoint.plan(), decision);
        checkpointStore.delete(runId);
        AtomicReference<@Nullable ReviewPlan> planRef = new AtomicReference<>(approvedPlan);
        List<ReviewOutcome.StageMetric> metrics = new CopyOnWriteArrayList<>();
        try {
            if (checkpoint.pausedAfterStage() == StageType.EXECUTE && checkpoint.report() != null) {
                Graph<ExecutionReport, Verdict> tailGraph = Graph.sequence(buildVerdictNode(request, planRef, metrics, eventSink)).build();
                Verdict verdict = GraphAgent.builder(tailGraph)
                        .name("review-verdict-resume")
                        .description("Resumes review from Verdict stage")
                        .build()
                        .result(checkpoint.report(), toAgentRunId(runId))
                        .output();
                return ReviewOutcome.<Verdict>builder()
                        .runId(runId)
                        .lastStage(StageType.VERDICT)
                        .status(ReviewStatus.COMPLETED)
                        .payload(verdict)
                        .metrics(metrics)
                        .message("Review completed after HITL")
                        .build();
            }
            Graph<ReviewPlan, Verdict> resumeGraph = Graph
                    .sequence(buildExecuteNode(request, session, decision.feedback(), metrics, eventSink))
                    .then(buildVerdictNode(request, planRef, metrics, eventSink))
                    .build();
            Verdict verdict = GraphAgent.builder(resumeGraph)
                    .name("review-resume-agent")
                    .description("Executes approved plan and delivers scored verdict")
                    .build()
                    .result(approvedPlan, toAgentRunId(runId))
                    .output();
            return ReviewOutcome.<Verdict>builder()
                    .runId(runId)
                    .lastStage(StageType.VERDICT)
                    .status(ReviewStatus.COMPLETED)
                    .payload(verdict)
                    .metrics(metrics)
                    .message("Review completed")
                    .build();
        } catch (RuntimeException ex) {
            return handleFailure(runId, StageType.EXECUTE, ex, metrics, eventSink);
        }
    }

    private void emitEvent(
            @Nullable Consumer<ReviewStreamEvent> sink, RunId runId,
            ReviewStreamEvent.EventType type, StageType stage,
            String message, @Nullable Object data
    ) {
        if (sink != null) {
            sink.accept(ReviewStreamEvent.builder()
                    .runId(runId)
                    .type(type)
                    .stage(stage)
                    .message(message)
                    .data(data)
                    .timestamp(Instant.now())
                    .build());
        }
    }

    private static ReviewOutcome.StageMetric metric(StageType stage, Instant started, Instant finished) {
        return ReviewOutcome.StageMetric.builder()
                .stage(stage)
                .startedAt(started)
                .finishedAt(finished)
                .durationMs(finished.toEpochMilli() - started.toEpochMilli())
                .build();
    }

    private static RunIdentification toAgentRunId(RunId runId) {
        return new RunIdentification(runId.value(), runId.value());
    }

    private Node<ReviewPlan, ExecutionReport> buildExecuteNode(
            ReviewRequest request, DataSourceSession session, @Nullable String humanFeedback,
            List<ReviewOutcome.StageMetric> metrics, @Nullable Consumer<ReviewStreamEvent> eventSink
    ) {
        RunId runId = request.runId();
        return Node.builder("execute")
                .inputType(ReviewPlan.class)
                .outputType(ExecutionReport.class)
                .action(plan -> {
                    Instant started = Instant.now();
                    emitEvent(eventSink, runId, ReviewStreamEvent.EventType.STAGE_STARTED, StageType.EXECUTE, "Executing approved plan with tools", null);
                    ExecutionReport report = executeAgent.execute(ExecuteStageInput.builder()
                            .request(request)
                            .session(session)
                            .approvedPlan(plan)
                            .humanFeedback(humanFeedback)
                            .eventSink(eventSink)
                            .build());
                    Instant finished = Instant.now();
                    metrics.add(metric(StageType.EXECUTE, started, finished));
                    emitEvent(eventSink, runId, ReviewStreamEvent.EventType.STAGE_COMPLETED, StageType.EXECUTE, "Execution completed", report);
                    HitlContext hitlContext = HitlContext.builder()
                            .runId(runId)
                            .stage(StageType.VERDICT)
                            .gateId(BEFORE_VERDICT_GATE)
                            .detail("Review execution report before final verdict")
                            .build();
                    Optional<HitlPolicy> triggered = hitlCoordinator.findTriggeredPolicy(hitlContext, report);
                    if (triggered.isPresent()) {
                        String gateId = triggered.get().gateId();
                        checkpointStore.save(runId, WorkflowCheckpoint.builder()
                                .request(request)
                                .pausedAfterStage(StageType.EXECUTE)
                                .gateId(gateId)
                                .plan(plan)
                                .report(report)
                                .build());
                        throw new InteractionRequiredException(report, toAgentRunId(runId), gateId);
                    }
                    return report;
                })
                .build();
    }

    private Node<ExecutionReport, Verdict> buildVerdictNode(
            ReviewRequest request, AtomicReference<@Nullable ReviewPlan> planRef,
            List<ReviewOutcome.StageMetric> metrics, @Nullable Consumer<ReviewStreamEvent> eventSink
    ) {
        RunId runId = request.runId();
        return Node.builder("verdict")
                .inputType(ExecutionReport.class)
                .outputType(Verdict.class)
                .action(report -> {
                    Instant started = Instant.now();
                    emitEvent(eventSink, runId, ReviewStreamEvent.EventType.STAGE_STARTED, StageType.VERDICT, "Evaluating findings and computing score", null);
                    Verdict verdict = verdictAgent.execute(VerdictStageInput.builder()
                            .request(request)
                            .approvedPlan(planRef.get())
                            .report(report)
                            .eventSink(eventSink)
                            .build());
                    Instant finished = Instant.now();
                    metrics.add(metric(StageType.VERDICT, started, finished));
                    emitEvent(eventSink, runId, ReviewStreamEvent.EventType.VERDICT, StageType.VERDICT, "Final verdict delivered", verdict);
                    emitEvent(eventSink, runId, ReviewStreamEvent.EventType.STAGE_COMPLETED, StageType.VERDICT, "Verdict stage completed", verdict.scoreCard());
                    return verdict;
                })
                .build();
    }

    private ReviewOutcome<Verdict> handleFailure(
            RunId runId, StageType stage, Throwable ex,
            List<ReviewOutcome.StageMetric> metrics,
            @Nullable Consumer<ReviewStreamEvent> eventSink
    ) {
        Throwable root = unwrapInteraction(ex);
        if (root instanceof InteractionRequiredException ire) {
            emitEvent(eventSink, runId, ReviewStreamEvent.EventType.HITL_REQUIRED, StageType.HITL,
                    "Human approval required at gate: " + ire.getPath(), ire.getPayload());
            return ReviewOutcome.<Verdict>builder()
                    .runId(runId)
                    .lastStage(StageType.HITL)
                    .status(ReviewStatus.AWAITING_HITL)
                    .pendingGateId(ire.getPath())
                    .pendingPayload(ire.getPayload())
                    .metrics(metrics)
                    .message("Awaiting human decision")
                    .build();
        }
        String message = ex.getMessage() == null || ex.getMessage().isBlank()
                ? ex.getClass().getSimpleName() : ex.getMessage();
        emitEvent(eventSink, runId, ReviewStreamEvent.EventType.ERROR, stage, message, null);
        return ReviewOutcome.<Verdict>builder()
                .runId(runId)
                .lastStage(stage)
                .status(ReviewStatus.FAILED)
                .metrics(metrics)
                .message(message)
                .build();
    }

    private Throwable unwrapInteraction(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof InteractionRequiredException) return cursor;
            cursor = cursor.getCause();
        }
        return ex;
    }
}
