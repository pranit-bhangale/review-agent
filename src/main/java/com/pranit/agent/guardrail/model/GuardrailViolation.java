package com.pranit.agent.guardrail.model;

import lombok.Builder;

@Builder
public record GuardrailViolation(
        ValidationPhase phase,
        String ruleName,
        String matchedTarget,
        String message
) {
}
