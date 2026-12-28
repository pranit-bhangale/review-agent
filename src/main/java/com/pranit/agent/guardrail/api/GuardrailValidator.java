package com.pranit.agent.guardrail.api;

import com.pranit.agent.guardrail.model.GuardrailResult;
import com.pranit.agent.guardrail.model.ValidationPhase;
import org.springframework.core.Ordered;

public interface GuardrailValidator extends Ordered {

    boolean supports(ValidationPhase phase);

    GuardrailResult validate(String text, ValidationPhase phase);
}
