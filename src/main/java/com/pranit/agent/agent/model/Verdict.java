package com.pranit.agent.agent.model;

import lombok.Builder;

import java.util.List;

@Builder
public record Verdict(
        String decision,
        String answer,
        ScoreCard scoreCard,
        List<String> keyFindings,
        List<String> citations,
        List<String> recommendations
) {
    public Verdict {
        keyFindings = keyFindings == null ? List.of() : List.copyOf(keyFindings);
        citations = citations == null ? List.of() : List.copyOf(citations);
        recommendations = recommendations == null ? List.of() : List.copyOf(recommendations);
    }
}
