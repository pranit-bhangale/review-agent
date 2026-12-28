package com.pranit.agent.hitl.exception;

import com.pranit.agent.shared.exception.ResourceNotFoundException;

public class CheckpointNotFoundException extends ResourceNotFoundException {

    public CheckpointNotFoundException(String runId) {
        super("No paused review checkpoint found for runId: " + runId);
    }
}
