package com.pranit.agent.shared.model;

import lombok.Builder;

import java.util.UUID;

@Builder
public record DataSourceId(String value) {
    public static DataSourceId generate() {
        return DataSourceId.builder().value("ds-" + UUID.randomUUID()).build();
    }
}
