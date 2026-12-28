package com.pranit.agent.hitl.model;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Builder
@ConfigurationProperties(prefix = "review.hitl")
public record HitlProperties(Gates gates) {
    public HitlProperties {
        if (gates == null) {
            gates = Gates.builder().afterPlan(true).beforeTool(false).beforeVerdict(false).build();
        }
    }

    @Builder
    public record Gates(boolean afterPlan, boolean beforeTool, boolean beforeVerdict) {
    }
}
