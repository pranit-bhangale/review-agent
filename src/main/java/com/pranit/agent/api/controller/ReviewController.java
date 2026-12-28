package com.pranit.agent.api.controller;

import com.pranit.agent.agent.model.ReviewPlan;
import com.pranit.agent.agent.model.ReviewRequest;
import com.pranit.agent.api.model.ResumeReviewRequest;
import com.pranit.agent.api.model.StartReviewRequest;
import com.pranit.agent.hitl.model.HitlDecision;
import com.pranit.agent.session.api.ReviewSessionService;
import com.pranit.agent.shared.model.DataSourceId;
import com.pranit.agent.shared.model.ReviewQuestion;
import com.pranit.agent.shared.model.ReviewStreamEvent;
import com.pranit.agent.shared.model.RunId;
import com.pranit.agent.shared.model.TokenUsage;
import com.pranit.agent.streaming.api.EventSource;
import com.pranit.agent.streaming.api.SseStreamer;
import com.pranit.agent.streaming.model.SseProperties;
import com.pranit.agent.streaming.model.StreamState;
import com.pranit.agent.workflow.api.ReviewOrchestrator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

@Validated
@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewOrchestrator orchestrator;
    private final SseStreamer sseStreamer;
    private final SseProperties sseProperties;
    private final ExecutorService virtualExecutor;
    private final ReviewSessionService sessionService;

    public ReviewController(
            ReviewOrchestrator orchestrator,
            SseStreamer sseStreamer,
            SseProperties sseProperties,
            @Qualifier("virtualThreadExecutor") ExecutorService virtualExecutor,
            ReviewSessionService sessionService
    ) {
        this.orchestrator = orchestrator;
        this.sseStreamer = sseStreamer;
        this.sseProperties = sseProperties;
        this.virtualExecutor = virtualExecutor;
        this.sessionService = sessionService;
    }

    @PostMapping(version = "v1", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter startReview(@Valid @RequestBody StartReviewRequest body) {
        sessionService.requireSession(body.sessionId());
        RunId runId = RunId.generate();
        ReviewRequest request = ReviewRequest.builder()
                .runId(runId)
                .sessionId(body.sessionId())
                .dataSourceId(DataSourceId.builder().value(body.dataSourceId()).build())
                .question(ReviewQuestion.builder()
                        .text(body.question())
                        .focusArea(body.focusArea())
                        .build())
                .build();

        return streamTask(runId.value(), runId, sink -> orchestrator.startReview(request, event -> {
            if (event.type() == ReviewStreamEvent.EventType.TOKEN_USAGE && event.data() instanceof TokenUsage usage) {
                sessionService.recordTokenUsage(body.sessionId(), usage);
            }
            sink.accept(event);
        }));
    }

    private SseEmitter streamTask(String streamId, RunId runId, Consumer<Consumer<ReviewStreamEvent>> task) {
        return sseStreamer.stream(streamId, () -> {
                    EventSource<ReviewStreamEvent> source = new EventSource<>(sseProperties.queueCapacity());
                    CompletableFuture.runAsync(() -> task.accept(source::publish), virtualExecutor)
                            .whenComplete((ignored, error) -> {
                                if (error != null) {
                                    Throwable cause = error.getCause() != null ? error.getCause() : error;
                                    source.publish(ReviewStreamEvent.builder()
                                            .runId(runId)
                                            .type(ReviewStreamEvent.EventType.ERROR)
                                            .message(cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage())
                                            .build());
                                }
                                source.finish();
                            });
                    return source;
                },
                event -> SseEmitter.event()
                        .name(event.type().name().toLowerCase(Locale.ROOT).replace('_', '-'))
                        .data(event)
        );
    }

    @PostMapping(value = "/{runId}/resume", version = "v1", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter resumeReview(@PathVariable @NotBlank String runId, @Valid @RequestBody ResumeReviewRequest body) {
        RunId id = RunId.builder().value(runId).build();
        HitlDecision<ReviewPlan> decision = HitlDecision.<ReviewPlan>builder()
                .action(body.action())
                .feedback(body.feedback())
                .modifiedPayload(body.modifiedPlan())
                .build();

        return streamTask(id.value() + "-resume", id, sink -> orchestrator.resumeReview(id, decision, sink));
    }

    @GetMapping(value = "/{streamId}/state", version = "v1")
    public ResponseEntity<StreamState> streamState(@PathVariable @NotBlank String streamId) {
        return sseStreamer.stateOf(streamId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping(value = "/{streamId}/stop", version = "v1")
    public ResponseEntity<Void> stopStream(@PathVariable @NotBlank String streamId) {
        return sseStreamer.stop(streamId) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @PostMapping(value = "/{streamId}/cancel", version = "v1")
    public ResponseEntity<Void> cancelStream(@PathVariable @NotBlank String streamId) {
        return sseStreamer.cancel(streamId) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }
}
