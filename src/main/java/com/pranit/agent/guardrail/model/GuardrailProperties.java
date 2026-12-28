package com.pranit.agent.guardrail.model;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

@Builder
@ConfigurationProperties(prefix = "review.guardrail")
public record GuardrailProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean strictMode,
        List<String> blockedWords,
        List<String> inputPatterns,
        List<String> outputPatterns,
        String inputViolationMessage,
        String outputViolationMessage
) {
    public GuardrailProperties {
        blockedWords = normalizeList(blockedWords);
        inputPatterns = normalizeList(inputPatterns);
        outputPatterns = normalizeList(outputPatterns);
        if (inputViolationMessage == null || inputViolationMessage.isBlank()) {
            inputViolationMessage = "Input security validation failed: Request violates safety policies.";
        }
        if (outputViolationMessage == null || outputViolationMessage.isBlank()) {
            outputViolationMessage = "Output security validation failed: Response withheld due to safety policies.";
        }
    }

    private static List<String> normalizeList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        return values.stream()
                .filter(v -> v != null && !v.isBlank())
                .map(String::trim)
                .toList();
    }
}
