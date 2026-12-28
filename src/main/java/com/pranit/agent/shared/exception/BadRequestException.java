package com.pranit.agent.shared.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends ReviewAgentException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    public BadRequestException(String message, Throwable cause) {
        super(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message, cause);
    }
}
