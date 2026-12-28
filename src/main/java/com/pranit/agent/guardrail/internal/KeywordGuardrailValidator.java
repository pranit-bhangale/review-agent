package com.pranit.agent.guardrail.internal;

import com.pranit.agent.guardrail.api.GuardrailValidator;
import com.pranit.agent.guardrail.model.GuardrailProperties;
import com.pranit.agent.guardrail.model.GuardrailResult;
import com.pranit.agent.guardrail.model.GuardrailViolation;
import com.pranit.agent.guardrail.model.ValidationPhase;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Strict, fail-fast, case-insensitive, word-boundary-aware blocked keyword validator.
 * Prevents false positives such as {@code "env"} matching {@code "environment"}.
 */
@Component
public class KeywordGuardrailValidator implements GuardrailValidator {

    private final GuardrailProperties properties;
    private final List<BlockedKeyword> blockedKeywords;

    public KeywordGuardrailValidator(GuardrailProperties properties) {
        this.properties = properties;
        this.blockedKeywords = properties.blockedWords().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .map(word -> new BlockedKeyword(
                        word,
                        Pattern.compile("(?<!\\w)" + Pattern.quote(word) + "(?!\\w)", Pattern.CASE_INSENSITIVE)
                ))
                .toList();
    }

    @Override
    public boolean supports(ValidationPhase phase) {
        return !blockedKeywords.isEmpty();
    }

    @Override
    public GuardrailResult validate(String text, ValidationPhase phase) {
        if (!StringUtils.hasText(text) || blockedKeywords.isEmpty()) {
            return GuardrailResult.success(text);
        }
        String violationMessage = phase == ValidationPhase.INPUT
                ? properties.inputViolationMessage()
                : properties.outputViolationMessage();

        for (BlockedKeyword keyword : blockedKeywords) {
            if (keyword.pattern().matcher(text).find()) {
                return GuardrailResult.failure(
                        List.of(GuardrailViolation.builder()
                                .phase(phase)
                                .ruleName("KEYWORD_BLOCKED")
                                .matchedTarget(keyword.word())
                                .message(violationMessage)
                                .build()),
                        violationMessage
                );
            }
        }
        return GuardrailResult.success(text);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private record BlockedKeyword(String word, Pattern pattern) {
    }
}
