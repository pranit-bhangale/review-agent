package com.pranit.agent.guardrail.api;

import com.pranit.agent.guardrail.model.GuardrailResult;
import com.pranit.agent.guardrail.model.ValidationPhase;

public interface GuardrailService {

    GuardrailResult evaluate(String text, ValidationPhase phase);

    void validateInput(String prompt);

    void validateOutput(String response);
}
