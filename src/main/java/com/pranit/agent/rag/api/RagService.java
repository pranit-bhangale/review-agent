package com.pranit.agent.rag.api;

import com.pranit.agent.rag.model.RagOptions;
import com.pranit.agent.rag.model.RetrievedChunk;
import com.pranit.agent.shared.model.DataSourceType;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

public interface RagService {

    int indexDocument(
            String dataSourceId, String sourceName, DataSourceType sourceType,
            Map<String, String> sectionsByCitation,
            @Nullable BiConsumer<Integer, Integer> onBatchProgress
    );

    List<RetrievedChunk> retrieve(
            String dataSourceId, String query, @Nullable RagOptions options
    );

    void deleteByDataSource(String dataSourceId);
}
