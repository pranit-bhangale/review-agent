package com.pranit.agent.datasource.internal.json;

import com.pranit.agent.shared.contract.DataSourceContent;
import com.pranit.agent.shared.model.DataSourceType;
import lombok.Builder;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@Builder
public record JsonDataSourceContent(
        String filename,
        JsonNode root,
        String summary,
        Map<String, Object> metadata
) implements DataSourceContent {

    @Override
    public DataSourceType type() {
        return DataSourceType.JSON;
    }
}
