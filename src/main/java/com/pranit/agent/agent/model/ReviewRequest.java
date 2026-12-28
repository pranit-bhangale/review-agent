package com.pranit.agent.agent.model;

import com.pranit.agent.shared.model.DataSourceId;
import com.pranit.agent.shared.model.ReviewQuestion;
import com.pranit.agent.shared.model.RunId;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

@Builder
public record ReviewRequest(
        RunId runId,
        @Nullable String sessionId,
        DataSourceId dataSourceId,
        ReviewQuestion question
) {
}
