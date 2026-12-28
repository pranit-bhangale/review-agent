package com.pranit.agent.shared.model;

import lombok.Builder;

import java.util.UUID;

@Builder
public record RunId(String value) {
    public static RunId generate() {
        return RunId.builder().value("run-" + UUID.randomUUID()).build();
    }
}
