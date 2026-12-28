package com.pranit.agent.shared.model;

import lombok.Builder;

/**
 * Indexed metadata for a registered tool used by the in-memory Tool Search mechanism
 * and display-name resolution inside observers.
 */
@Builder
public record ToolDescriptor(
        String rawName,
        String displayName,
        String description,
        double score
) {
}
