package com.pranit.agent.api.model;

import com.pranit.agent.agent.model.ReviewPlan;
import com.pranit.agent.hitl.model.HitlDecision;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
public record ResumeReviewRequest(
        @NotNull(message = "HITL action (APPROVE, MODIFY, or REJECT) is required")
        HitlDecision.Action action,
        @Size(max = 2000, message = "feedback must be at most 2000 characters")
        String feedback,
        ReviewPlan modifiedPlan
) {
}
