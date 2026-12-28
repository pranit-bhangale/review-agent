package com.pranit.agent.datasource.model;

import com.pranit.agent.shared.contract.DataSourceConfig;
import lombok.Builder;

@Builder
public record JsonDataSourceConfig(String name, byte[] content, String originalFilename) implements DataSourceConfig {
    public JsonDataSourceConfig {
        originalFilename = originalFilename == null ? name : originalFilename;
    }
}
