package com.pranit.agent.datasource.model;

import com.pranit.agent.shared.contract.DataSourceConfig;
import lombok.Builder;

@Builder
public record PdfDataSourceConfig(String name, byte[] content, String originalFilename) implements DataSourceConfig {
    public PdfDataSourceConfig {
        originalFilename = originalFilename == null ? name : originalFilename;
    }
}
