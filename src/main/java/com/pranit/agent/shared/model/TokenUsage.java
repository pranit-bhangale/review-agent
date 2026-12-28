package com.pranit.agent.shared.model;

import lombok.Builder;

@Builder
public record TokenUsage(
        long promptTokens,
        long completionTokens,
        long totalTokens
) {
    public static TokenUsage zero() {
        return TokenUsage.builder()
                .promptTokens(0L)
                .completionTokens(0L)
                .totalTokens(0L)
                .build();
    }

    public TokenUsage plus(TokenUsage other) {
        if (other == null) {
            return this;
        }
        return TokenUsage.builder()
                .promptTokens(this.promptTokens + other.promptTokens)
                .completionTokens(this.completionTokens + other.completionTokens)
                .totalTokens(this.totalTokens + other.totalTokens)
                .build();
    }
}
