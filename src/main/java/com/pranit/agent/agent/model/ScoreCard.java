package com.pranit.agent.agent.model;

import lombok.Builder;

import java.util.Map;

@Builder
public record ScoreCard(
        int overallScore,
        boolean passed,
        int threshold,
        double confidence,
        Map<String, Integer> dimensionScores,
        String summary
) {
    public ScoreCard {
        dimensionScores = dimensionScores == null ? Map.of() : Map.copyOf(dimensionScores);
    }
}
