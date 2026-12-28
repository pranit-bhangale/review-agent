package com.pranit.agent.shared.model;

import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
public record ReviewOutcome<T>(
        RunId runId,
        StageType lastStage,
        ReviewStatus status,
        T payload,
        String pendingGateId,
        Object pendingPayload,
        List<StageMetric> metrics,
        String message
) {
    public ReviewOutcome {
        metrics = metrics == null ? List.of() : List.copyOf(metrics);
    }

    @Builder
    public record StageMetric(StageType stage, Instant startedAt, Instant finishedAt, long durationMs) {
    }
}
