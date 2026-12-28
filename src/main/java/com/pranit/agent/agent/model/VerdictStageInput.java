package com.pranit.agent.agent.model;

import com.pranit.agent.shared.model.ReviewStreamEvent;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

@Builder
public record VerdictStageInput(
        ReviewRequest request,
        @Nullable ReviewPlan approvedPlan,
        ExecutionReport report,
        @Nullable Consumer<ReviewStreamEvent> eventSink
) {
}
