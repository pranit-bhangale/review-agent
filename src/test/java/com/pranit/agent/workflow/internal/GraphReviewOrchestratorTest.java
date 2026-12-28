package com.pranit.agent.workflow.internal;

import com.pranit.agent.agent.model.ExecuteStageInput;
import com.pranit.agent.agent.model.ExecutionReport;
import com.pranit.agent.agent.model.PlanStageInput;
import com.pranit.agent.agent.model.ReviewPlan;
import com.pranit.agent.agent.model.ReviewRequest;
import com.pranit.agent.agent.model.ScoreCard;
import com.pranit.agent.agent.model.Verdict;
import com.pranit.agent.agent.model.VerdictStageInput;
import com.pranit.agent.datasource.api.DataSourceService;
import com.pranit.agent.datasource.model.DataSourceSession;
import com.pranit.agent.hitl.api.HitlCoordinator;
import com.pranit.agent.hitl.internal.AfterPlanHitlPolicy;
import com.pranit.agent.hitl.internal.InMemoryHitlCheckpointStore;
import com.pranit.agent.hitl.model.HitlDecision;
import com.pranit.agent.hitl.model.HitlProperties;
import com.pranit.agent.shared.contract.DataSourceConfig;
import com.pranit.agent.shared.contract.ReviewAgentStage;
import com.pranit.agent.shared.model.DataSourceDescriptor;
import com.pranit.agent.shared.model.DataSourceId;
import com.pranit.agent.shared.model.DataSourceType;
import com.pranit.agent.shared.model.ReviewQuestion;
import com.pranit.agent.shared.model.ReviewStatus;
import com.pranit.agent.shared.model.ReviewStreamEvent;
import com.pranit.agent.shared.model.RunId;
import com.pranit.agent.shared.model.StageType;
import com.pranit.agent.workflow.model.WorkflowCheckpoint;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphReviewOrchestratorTest {

    @Test
    void pausesAfterPlanThenResumesThroughExecuteAndVerdict() {
        var dsId = DataSourceId.generate();
        var descriptor = DataSourceDescriptor.builder()
                .id(dsId)
                .name("sample.json")
                .type(DataSourceType.JSON)
                .summary("summary")
                .metadata(Map.of())
                .attachedAt(Instant.now())
                .build();
        var session = DataSourceSession.builder()
                .descriptor(descriptor)
                .metadataTools(new ToolCallback[0])
                .queryTools(new ToolCallback[0])
                .build();

        DataSourceService fakeDs = new DataSourceService() {
            @Override public <C extends DataSourceConfig> DataSourceDescriptor attach(C config) { return descriptor; }
            @Override public DataSourceDescriptor uploadDocument(MultipartFile file, String customName) { return descriptor; }
            @Override public DataSourceSession requireSession(DataSourceId id) { return session; }
            @Override public DataSourceDescriptor getDescriptor(DataSourceId id) { return descriptor; }
            @Override public List<DataSourceDescriptor> listAll() { return List.of(descriptor); }
            @Override public void remove(DataSourceId id) {}
        };

        ReviewAgentStage<PlanStageInput, ReviewPlan> planStage = stubStage(
                StageType.PLAN, "plan",
                new ParameterizedTypeReference<>() {}, new ParameterizedTypeReference<>() {},
                ReviewPlan.builder()
                        .objective("Check records")
                        .steps(List.of(ReviewPlan.PlanStep.builder().order(1).title("Inspect").action("Read JSON").targetHint("$").expectedEvidence("values").build()))
                        .estimatedScope("small")
                        .rationale("rationale")
                        .build()
        );
        ReviewAgentStage<ExecuteStageInput, ExecutionReport> executeStage = stubStage(
                StageType.EXECUTE, "execute",
                new ParameterizedTypeReference<>() {}, new ParameterizedTypeReference<>() {},
                ExecutionReport.builder().summary("Found valid data").findings(List.of()).citations(List.of("$.items[0]")).limitations(List.of()).build()
        );
        ReviewAgentStage<VerdictStageInput, Verdict> verdictStage = stubStage(
                StageType.VERDICT, "verdict",
                new ParameterizedTypeReference<>() {}, new ParameterizedTypeReference<>() {},
                Verdict.builder()
                        .decision("PASS")
                        .answer("Looks good")
                        .scoreCard(ScoreCard.builder().overallScore(88).passed(true).threshold(70).confidence(0.9).dimensionScores(Map.of("accuracy", 90)).summary("PASS").build())
                        .keyFindings(List.of("Valid"))
                        .citations(List.of("$.items[0]"))
                        .recommendations(List.of())
                        .build()
        );

        var hitlProps = HitlProperties.builder()
                .gates(HitlProperties.Gates.builder().afterPlan(true).beforeTool(false).beforeVerdict(false).build())
                .build();
        var hitlCoordinator = new HitlCoordinator(List.of(new AfterPlanHitlPolicy(hitlProps)));
        var checkpointStore = new InMemoryHitlCheckpointStore<WorkflowCheckpoint>();

        var orchestrator = new GraphReviewOrchestrator(fakeDs, planStage, executeStage, verdictStage, hitlCoordinator, checkpointStore);

        var runId = RunId.generate();
        var events = new ArrayList<ReviewStreamEvent>();
        var first = orchestrator.startReview(
                ReviewRequest.builder().runId(runId).dataSourceId(dsId).question(ReviewQuestion.of("Review this file")).build(),
                events::add
        );

        assertEquals(ReviewStatus.AWAITING_HITL, first.status());
        assertEquals("after-plan", first.pendingGateId());
        assertTrue(events.stream().anyMatch(e -> e.type() == ReviewStreamEvent.EventType.HITL_REQUIRED));

        var resumedEvents = new ArrayList<ReviewStreamEvent>();
        var resumed = orchestrator.resumeReview(
                runId,
                HitlDecision.<ReviewPlan>builder().action(HitlDecision.Action.APPROVE).feedback("Looks great").build(),
                resumedEvents::add
        );

        assertEquals(ReviewStatus.COMPLETED, resumed.status());
        assertNotNull(resumed.payload());
        assertEquals(88, resumed.payload().scoreCard().overallScore());
        assertTrue(resumedEvents.stream().anyMatch(e -> e.type() == ReviewStreamEvent.EventType.VERDICT));
    }

    private static <I, O> ReviewAgentStage<I, O> stubStage(
            StageType stage,
            String name,
            ParameterizedTypeReference<I> inType,
            ParameterizedTypeReference<O> outType,
            O output
    ) {
        return new ReviewAgentStage<>() {
            @Override public StageType stage() { return stage; }
            @Override public String name() { return name; }
            @Override public ParameterizedTypeReference<I> inputType() { return inType; }
            @Override public ParameterizedTypeReference<O> outputType() { return outType; }
            @Override public O execute(I input) { return output; }
        };
    }
}
