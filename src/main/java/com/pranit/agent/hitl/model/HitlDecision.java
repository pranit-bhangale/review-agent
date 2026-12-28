package com.pranit.agent.hitl.model;

import lombok.Builder;

@Builder
public record HitlDecision<T>(
        Action action,
        String feedback,
        T modifiedPayload
) {
    public enum Action {
        APPROVE,
        MODIFY,
        REJECT
    }
}
