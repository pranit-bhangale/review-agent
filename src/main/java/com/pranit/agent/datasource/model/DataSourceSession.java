package com.pranit.agent.datasource.model;

import com.pranit.agent.shared.model.DataSourceDescriptor;
import lombok.Builder;
import org.springframework.ai.tool.ToolCallback;

@Builder
public record DataSourceSession(
        DataSourceDescriptor descriptor,
        ToolCallback[] metadataTools,
        ToolCallback[] queryTools
) {
}
