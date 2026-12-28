package com.pranit.agent.rag.model;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Builder
@ConfigurationProperties(prefix = "review.rag")
public record RagProperties(
        int topK,
        int rerankTopK,
        double similarityThreshold,
        int chunkSize,
        int chunkOverlap,
        boolean rerankEnabled,
        boolean queryOptimizationEnabled
) {
    public RagProperties {
        if (topK < 1) topK = 12;
        if (rerankTopK < 1) rerankTopK = 5;
        if (similarityThreshold <= 0.0 || similarityThreshold > 1.0) similarityThreshold = 0.45;
        if (chunkSize < 200) chunkSize = 900;
        if (chunkOverlap < 0 || chunkOverlap >= chunkSize) chunkOverlap = 150;
    }
}
