package com.pranit.agent.agent.model;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Builder
@ConfigurationProperties(prefix = "review.scoring")
public record ScoringProperties(
        int passThreshold,
        double accuracyWeight,
        double completenessWeight,
        double evidenceWeight,
        double clarityWeight
) {
    public ScoringProperties {
        if (passThreshold <= 0 || passThreshold > 100) passThreshold = 70;
        if (accuracyWeight <= 0) accuracyWeight = 0.35;
        if (completenessWeight <= 0) completenessWeight = 0.30;
        if (evidenceWeight <= 0) evidenceWeight = 0.25;
        if (clarityWeight <= 0) clarityWeight = 0.10;
    }
}
