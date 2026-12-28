package com.pranit.agent.workflow.model;

import com.pranit.agent.agent.model.ExecutionReport;
import com.pranit.agent.agent.model.ReviewPlan;
import com.pranit.agent.agent.model.ReviewRequest;
import com.pranit.agent.shared.model.StageType;
import lombok.Builder;

@Builder
public record WorkflowCheckpoint(
        ReviewRequest request,
        StageType pausedAfterStage,
        String gateId,
        ReviewPlan plan,
        ExecutionReport report
) {
}
