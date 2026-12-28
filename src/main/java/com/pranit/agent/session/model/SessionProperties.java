package com.pranit.agent.session.model;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Builder
@ConfigurationProperties(prefix = "review.session")
public record SessionProperties(
        Duration ttl,
        int compactionTriggerTurns,
        int compactionLastTurns
) {
    public SessionProperties {
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            ttl = Duration.ofHours(24);
        }
        if (compactionTriggerTurns < 1) {
            compactionTriggerTurns = 10;
        }
        if (compactionLastTurns < 1) {
            compactionLastTurns = 6;
        }
    }
}
