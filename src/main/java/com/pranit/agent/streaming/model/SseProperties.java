
package com.pranit.agent.streaming.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Builder
@Validated
@ConfigurationProperties(prefix = "review.sse")
public record SseProperties(
        @DefaultValue("200") @Positive int maxStreams,
        @DefaultValue("256") @Positive int queueCapacity,
        @DefaultValue("15s") Duration heartbeatInterval,
        @DefaultValue("30m") Duration emitterTimeout,
        @DefaultValue("done") @NotBlank String doneEventName,
        @DefaultValue("stream-error") @NotBlank String errorEventName
) {
}
