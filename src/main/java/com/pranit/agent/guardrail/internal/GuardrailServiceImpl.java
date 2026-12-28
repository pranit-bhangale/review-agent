package com.pranit.agent.guardrail.internal;

import com.pranit.agent.guardrail.api.GuardrailService;
import com.pranit.agent.guardrail.api.GuardrailValidator;
import com.pranit.agent.guardrail.exception.GuardrailViolationException;
import com.pranit.agent.guardrail.model.GuardrailProperties;
import com.pranit.agent.guardrail.model.GuardrailResult;
import com.pranit.agent.guardrail.model.ValidationPhase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Strict, fail-fast composite orchestrator executing all registered {@link GuardrailValidator}s.
 */
@Slf4j
@Service
public class GuardrailServiceImpl implements GuardrailService {

    private final GuardrailProperties properties;
    private final List<GuardrailValidator> validators;

    public GuardrailServiceImpl(GuardrailProperties properties, List<GuardrailValidator> validators) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.validators = new ArrayList<>(validators);
        AnnotationAwareOrderComparator.sort(this.validators);
    }

    @Override
    public GuardrailResult evaluate(String text, ValidationPhase phase) {
        Objects.requireNonNull(phase, "phase must not be null");
        if (!properties.enabled()) {
            return GuardrailResult.success(text);
        }
        for (GuardrailValidator validator : validators) {
            if (!validator.supports(phase)) {
                continue;
            }
            GuardrailResult result = validator.validate(text, phase);
            if (!result.valid()) {
                String ruleName = result.violations().isEmpty()
                        ? "UNKNOWN"
                        : result.violations().getFirst().ruleName();
                log.warn("[GUARDRAIL] [CHECK-FAILED] phase={}, validator={}, rule={}",
                        phase, validator.getClass().getSimpleName(), ruleName);
                return result;
            }
        }
        return GuardrailResult.success(text);
    }

    @Override
    public void validateInput(String prompt) {
        GuardrailResult result = evaluate(prompt, ValidationPhase.INPUT);
        if (!result.valid()) {
            throw new GuardrailViolationException(
                    ValidationPhase.INPUT, result.violations(), result.getFirstViolationMessage()
            );
        }
    }

    @Override
    public void validateOutput(String response) {
        GuardrailResult result = evaluate(response, ValidationPhase.OUTPUT);
        if (!result.valid()) {
            throw new GuardrailViolationException(
                    ValidationPhase.OUTPUT, result.violations(), result.getFirstViolationMessage()
            );
        }
    }
}
