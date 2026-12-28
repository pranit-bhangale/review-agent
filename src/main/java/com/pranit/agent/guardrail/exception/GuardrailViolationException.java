package com.pranit.agent.guardrail.exception;

import com.pranit.agent.guardrail.model.GuardrailViolation;
import com.pranit.agent.guardrail.model.ValidationPhase;
import com.pranit.agent.shared.exception.ReviewAgentException;
import org.springframework.http.HttpStatus;

import java.util.List;

public class GuardrailViolationException extends ReviewAgentException {

    private final ValidationPhase phase;
    private final List<GuardrailViolation> violations;

    public GuardrailViolationException(ValidationPhase phase, List<GuardrailViolation> violations, String message) {
        super(HttpStatus.BAD_REQUEST, "GUARDRAIL_VIOLATION", message);
        this.phase = phase;
        this.violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public ValidationPhase getPhase() {
        return phase;
    }

    public List<GuardrailViolation> getViolations() {
        return violations;
    }
}
