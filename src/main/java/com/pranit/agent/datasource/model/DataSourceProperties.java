package com.pranit.agent.datasource.model;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Builder
@ConfigurationProperties(prefix = "review.datasource")
public record DataSourceProperties(
        int maxChunkChars,
        int maxPdfPages
) {
    public DataSourceProperties {
        if (maxChunkChars < 200) maxChunkChars = 4000;
        if (maxPdfPages < 1) maxPdfPages = 200;
    }
}
