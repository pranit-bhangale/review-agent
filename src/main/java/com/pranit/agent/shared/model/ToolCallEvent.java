package com.pranit.agent.shared.model;

import lombok.Builder;
import org.jspecify.annotations.Nullable;

/**
 * Event payload emitted whenever an AI tool invocation starts or completes.
 * Keeps {@code responsePreview} bounded to avoid leaking large payloads over SSE.
 */
@Builder
public record ToolCallEvent(
        String id,
        String name,
        Phase phase,
        int payloadChars,
        @Nullable String responsePreview
) {
    public enum Phase {
        STARTED,
        COMPLETED
    }
}
