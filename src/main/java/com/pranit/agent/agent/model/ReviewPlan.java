package com.pranit.agent.agent.model;

import lombok.Builder;

import java.util.List;

@Builder
public record ReviewPlan(
        String objective,
        List<PlanStep> steps,
        String estimatedScope,
        String rationale
) {
    public ReviewPlan {
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    @Builder
    public record PlanStep(
            int order,
            String title,
            String action,
            String targetHint,
            String expectedEvidence
    ) {
    }
}
