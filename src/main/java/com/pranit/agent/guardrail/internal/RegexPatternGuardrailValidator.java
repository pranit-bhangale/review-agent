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
 * Strict, fail-fast pre-compiled regex validator detecting prompt injections, jailbreaks,
 * API keys, JWTs, JDBC credentials, and internal prompt leaks.
 */
@Component
public class RegexPatternGuardrailValidator implements GuardrailValidator {

    private final GuardrailProperties properties;
    private final List<Pattern> compiledInputPatterns;
    private final List<Pattern> compiledOutputPatterns;

    public RegexPatternGuardrailValidator(GuardrailProperties properties) {
        this.properties = properties;
        this.compiledInputPatterns = compile(properties.inputPatterns());
        this.compiledOutputPatterns = compile(properties.outputPatterns());
    }

    @Override
    public boolean supports(ValidationPhase phase) {
        return phase == ValidationPhase.INPUT
                ? !compiledInputPatterns.isEmpty()
                : !compiledOutputPatterns.isEmpty();
    }

    @Override
    public GuardrailResult validate(String text, ValidationPhase phase) {
        if (!StringUtils.hasText(text)) {
            return GuardrailResult.success(text);
        }
        List<Pattern> targetPatterns = phase == ValidationPhase.INPUT
                ? compiledInputPatterns
                : compiledOutputPatterns;
        if (targetPatterns.isEmpty()) {
            return GuardrailResult.success(text);
        }
        String violationMessage = phase == ValidationPhase.INPUT
                ? properties.inputViolationMessage()
                : properties.outputViolationMessage();

        for (Pattern pattern : targetPatterns) {
            if (pattern.matcher(text).find()) {
                return GuardrailResult.failure(
                        List.of(GuardrailViolation.builder()
                                .phase(phase)
                                .ruleName("REGEX_PATTERN_MATCH")
                                .matchedTarget(pattern.pattern())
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
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    private static List<Pattern> compile(List<String> patterns) {
        return patterns.stream()
                .filter(StringUtils::hasText)
                .map(p -> Pattern.compile(p, Pattern.CASE_INSENSITIVE | Pattern.DOTALL))
                .toList();
    }
}
