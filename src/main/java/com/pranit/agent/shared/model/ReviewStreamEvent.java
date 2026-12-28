package com.pranit.agent.shared.model;

import lombok.Builder;

import java.time.Instant;
import java.util.Map;

@Builder
public record ReviewStreamEvent(
        RunId runId,
        EventType type,
        StageType stage,
        String message,
        Object data,
        Instant timestamp,
        Map<String, Object> meta
) {
    public enum EventType {
        STAGE_STARTED,
        TOKEN,
        TOKEN_USAGE,
        TOOL_CALL,
        HITL_REQUIRED,
        STAGE_COMPLETED,
        VERDICT,
        ERROR,
        DONE
    }

    public ReviewStreamEvent {
        timestamp = timestamp == null ? Instant.now() : timestamp;
        meta = meta == null ? Map.of() : Map.copyOf(meta);
    }
}
