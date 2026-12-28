package com.pranit.agent.shared.contract;

import com.pranit.agent.shared.model.StageType;
import org.springframework.core.ParameterizedTypeReference;

public interface ReviewAgentStage<I, O> {

    StageType stage();

    String name();

    ParameterizedTypeReference<I> inputType();

    ParameterizedTypeReference<O> outputType();

    O execute(I input);
}
