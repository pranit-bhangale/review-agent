package com.pranit.agent.guardrail.model;

import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Builder
public record GuardrailResult(
        boolean valid,
        @Nullable String text,
        List<GuardrailViolation> violations,
        @Nullable String violationMessage
) {
    public GuardrailResult {
        violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public static GuardrailResult success(@Nullable String text) {
        return GuardrailResult.builder()
                .valid(true)
                .text(text)
                .violations(List.of())
                .build();
    }

    public static GuardrailResult failure(List<GuardrailViolation> violations, String violationMessage) {
        return GuardrailResult.builder()
                .valid(false)
                .violations(violations)
                .violationMessage(violationMessage)
                .build();
    }

    public String getFirstViolationMessage() {
        if (!violations.isEmpty() && violations.getFirst().message() != null) {
            return violations.getFirst().message();
        }
        return violationMessage != null ? violationMessage : "Request violates safety policies.";
    }
}
