package com.pranit.agent.shared.exception;

import org.springframework.http.HttpStatus;

public class TooManyRequestsException extends ReviewAgentException {

    public TooManyRequestsException(String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", message);
    }
}
