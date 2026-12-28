package com.pranit.agent.agent.model;

import com.pranit.agent.datasource.model.DataSourceSession;
import com.pranit.agent.shared.model.ReviewStreamEvent;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

@Builder
public record ExecuteStageInput(
        ReviewRequest request,
        DataSourceSession session,
        ReviewPlan approvedPlan,
        @Nullable String humanFeedback,
        @Nullable Consumer<ReviewStreamEvent> eventSink
) {
}
