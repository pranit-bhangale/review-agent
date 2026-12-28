package com.pranit.agent.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
public record StartReviewRequest(
        @NotBlank(message = "sessionId is required — create a session first")
        String sessionId,
        @NotBlank(message = "dataSourceId is required")
        String dataSourceId,
        @NotBlank(message = "question is required")
        @Size(max = 4000, message = "question must be at most 4000 characters")
        String question,
        @Size(max = 100, message = "focusArea must be at most 100 characters")
        String focusArea
) {
}
