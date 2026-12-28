package com.pranit.agent.shared.model;

import lombok.Builder;

import java.time.Instant;
import java.util.Map;

@Builder
public record DataSourceDescriptor(
        DataSourceId id,
        String name,
        DataSourceType type,
        String summary,
        Map<String, Object> metadata,
        Instant attachedAt
) {
    public DataSourceDescriptor {
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}
