package com.pranit.agent.shared.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends ReviewAgentException {

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", message);
    }
}
