package com.pranit.agent.rag.model;

import lombok.Builder;
import org.jspecify.annotations.Nullable;

@Builder
public record RagOptions(
        @Nullable Integer topK,
        @Nullable Integer rerankTopK,
        @Nullable Double similarityThreshold,
        @Nullable Boolean rerankEnabled,
        @Nullable Boolean queryOptimizationEnabled
) {
    public static RagOptions defaults() {
        return RagOptions.builder().build();
    }
}
