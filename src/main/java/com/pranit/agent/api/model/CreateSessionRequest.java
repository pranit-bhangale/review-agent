package com.pranit.agent.api.model;

import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
public record CreateSessionRequest(
        @Size(max = 200, message = "Session title must be at most 200 characters")
        String title,
        @Size(max = 64, message = "dataSourceId must be at most 64 characters")
        String dataSourceId
) {
}
