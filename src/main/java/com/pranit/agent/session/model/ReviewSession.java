package com.pranit.agent.session.model;

import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

@Builder
public record ReviewSession(
        String id,
        String title,
        @Nullable String dataSourceId,
        long promptTokens,
        long completionTokens,
        long totalTokens,
        Instant createdAt,
        Instant updatedAt
) {
}
