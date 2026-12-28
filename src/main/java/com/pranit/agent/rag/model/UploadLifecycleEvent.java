package com.pranit.agent.rag.model;

import com.pranit.agent.shared.model.DataSourceDescriptor;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

@Builder
public record UploadLifecycleEvent(
        Phase phase,
        @Nullable String dataSourceId,
        String name,
        int progress,
        int indexedChunks,
        int totalChunks,
        String message,
        @Nullable DataSourceDescriptor descriptor,
        Instant timestamp
) {
    public enum Phase {
        UPLOADING,
        INDEXING,
        INDEXED,
        UPLOADED,
        FAILED
    }

    public UploadLifecycleEvent {
        timestamp = timestamp == null ? Instant.now() : timestamp;
    }
}
