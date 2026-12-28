package com.pranit.agent.session.exception;

import com.pranit.agent.shared.exception.ResourceNotFoundException;

public class SessionNotFoundException extends ResourceNotFoundException {

    public SessionNotFoundException(String sessionId) {
        super("Review session not found: " + sessionId);
    }
}
