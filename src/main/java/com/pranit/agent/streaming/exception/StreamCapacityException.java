package com.pranit.agent.streaming.exception;

import com.pranit.agent.shared.exception.TooManyRequestsException;

public class StreamCapacityException extends TooManyRequestsException {

    public StreamCapacityException(String message) {
        super(message);
    }
}
