package com.pranit.agent.shared.exception;

import org.springframework.http.HttpStatus;

public class AgentExecutionException extends ReviewAgentException {

    public AgentExecutionException(String message) {
        super(HttpStatus.BAD_GATEWAY, "AGENT_EXECUTION_ERROR", message);
    }

    public AgentExecutionException(String message, Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, "AGENT_EXECUTION_ERROR", message, cause);
    }
}
