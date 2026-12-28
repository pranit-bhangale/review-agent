package com.pranit.agent.rag.internal;

import com.pranit.agent.shared.model.DataSourceType;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Template Method Pattern for the RAG document ingestion pipeline:
 * <ol>
 *   <li>{@link #buildSourceDocuments(String, String, DataSourceType, Map)}</li>
 *   <li>{@link #splitDocuments(List, int, int)} using Spring AI's built-in {@link TokenTextSplitter}</li>
 *   <li>{@link #tagChunks(String, String, DataSourceType, List)}</li>
 *   <li>{@link #storeChunks(List, BiConsumer)}</li>
 * </ol>
 */
public abstract class AbstractDocumentIngestionTemplate {

    public final int ingest(
            String dataSourceId,
            String sourceName,
            DataSourceType sourceType,
            Map<String, String> sectionsByCitation,
            int chunkSize,
            int chunkOverlap,
            @Nullable BiConsumer<Integer, Integer> onBatchProgress
    ) {
        List<Document> sourceDocs = buildSourceDocuments(dataSourceId, sourceName, sourceType, sectionsByCitation);
        if (sourceDocs.isEmpty()) {
            return 0;
        }
        List<Document> splitDocs = splitDocuments(sourceDocs, chunkSize, chunkOverlap);
        List<Document> taggedDocs = tagChunks(dataSourceId, sourceName, sourceType, splitDocs);
        return storeChunks(taggedDocs, onBatchProgress);
    }

    protected List<Document> buildSourceDocuments(
            String dataSourceId,
            String sourceName,
            DataSourceType sourceType,
            Map<String, String> sectionsByCitation
    ) {
        List<Document> docs = new ArrayList<>();
        for (Map.Entry<String, String> entry : sectionsByCitation.entrySet()) {
            String text = entry.getValue();
            if (text == null || text.isBlank()) {
                continue;
            }
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("datasourceId", dataSourceId);
            metadata.put("sourceName", sourceName);
            metadata.put("sourceType", sourceType.name());
            metadata.put("citation", entry.getKey());
            docs.add(new Document(text.strip(), metadata));
        }
        return docs;
    }

    protected List<Document> splitDocuments(List<Document> sourceDocs, int chunkSize, int chunkOverlap) {
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(Math.max(100, chunkSize))
                .withMinChunkSizeChars(Math.max(50, Math.min(chunkSize / 2, 350)))
                .withMinChunkLengthToEmbed(5)
                .withMaxNumChunks(10_000)
                .withKeepSeparator(true)
                .build();
        return splitter.apply(sourceDocs);
    }

    protected List<Document> tagChunks(
            String dataSourceId,
            String sourceName,
            DataSourceType sourceType,
            List<Document> splitDocs
    ) {
        List<Document> tagged = new ArrayList<>(splitDocs.size());
        for (int i = 0; i < splitDocs.size(); i++) {
            Document doc = splitDocs.get(i);
            Map<String, Object> meta = new LinkedHashMap<>(doc.getMetadata());
            String baseCitation = String.valueOf(meta.getOrDefault("citation", "chunk"));
            String chunkCitation = baseCitation + "#c" + (i + 1);
            String id = UUID.nameUUIDFromBytes(
                    (dataSourceId + "::" + chunkCitation).getBytes(StandardCharsets.UTF_8)
            ).toString();
            meta.put("datasourceId", dataSourceId);
            meta.put("sourceName", sourceName);
            meta.put("sourceType", sourceType.name());
            meta.put("citation", chunkCitation);
            meta.put("chunkIndex", i);
            tagged.add(new Document(id, doc.getText() == null ? "" : doc.getText(), meta));
        }
        return tagged;
    }

    protected abstract int storeChunks(
            List<Document> taggedDocs,
            @Nullable BiConsumer<Integer, Integer> onBatchProgress
    );
}
