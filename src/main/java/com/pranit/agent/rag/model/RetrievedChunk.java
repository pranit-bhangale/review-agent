package com.pranit.agent.rag.model;

import lombok.Builder;

import java.util.Map;

@Builder
public record RetrievedChunk(
        String id,
        String citation,
        String content,
        double vectorScore,
        double rerankScore,
        Map<String, Object> metadata
) {
    public RetrievedChunk {
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}
