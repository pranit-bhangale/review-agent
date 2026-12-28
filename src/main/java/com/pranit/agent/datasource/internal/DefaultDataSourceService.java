package com.pranit.agent.datasource.internal;

import com.pranit.agent.datasource.api.DataSourceService;
import com.pranit.agent.datasource.exception.DataSourceOperationException;
import com.pranit.agent.datasource.internal.json.JsonDataSourceContent;
import com.pranit.agent.datasource.internal.pdf.PdfDataSourceContent;
import com.pranit.agent.datasource.internal.persistence.DataSourceEntity;
import com.pranit.agent.datasource.internal.persistence.DataSourceRepository;
import com.pranit.agent.datasource.model.DataSourceSession;
import com.pranit.agent.datasource.model.JsonDataSourceConfig;
import com.pranit.agent.datasource.model.PdfDataSourceConfig;
import com.pranit.agent.rag.api.RagService;
import com.pranit.agent.rag.model.RetrievedChunk;
import com.pranit.agent.rag.model.UploadLifecycleEvent;
import com.pranit.agent.shared.annotation.ToolDisplayName;
import com.pranit.agent.shared.contract.DataSourceConfig;
import com.pranit.agent.shared.contract.DataSourceContent;
import com.pranit.agent.shared.contract.DataSourceReader;
import com.pranit.agent.shared.exception.BadRequestException;
import com.pranit.agent.shared.exception.ResourceNotFoundException;
import com.pranit.agent.shared.model.DataSourceDescriptor;
import com.pranit.agent.shared.model.DataSourceId;
import com.pranit.agent.shared.model.DataSourceType;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

@Slf4j
@Service
@RequiredArgsConstructor
public class DefaultDataSourceService implements DataSourceService {

    private final DataSourceReaderRegistry registry;
    private final DataSourceRepository dataSourceRepository;
    private final RagService ragService;
    private final Map<DataSourceId, DataSourceSession> sessions = new ConcurrentHashMap<>();

    @Override
    @SuppressWarnings("unchecked")
    public <C extends DataSourceConfig> DataSourceDescriptor attach(C config) {
        DataSourceReader<C, DataSourceContent> reader = registry.resolve((Class<C>) config.getClass());
        DataSourceContent content = reader.load(config);
        DataSourceId id = DataSourceId.generate();
        Instant now = Instant.now();
        DataSourceDescriptor descriptor = DataSourceDescriptor.builder()
                .id(id)
                .name(config.name())
                .type(content.type())
                .summary(content.summary())
                .metadata(content.metadata())
                .attachedAt(now)
                .build();
        ToolCallback[] queryTools = appendRagTool(id.value(), reader.queryTools(content));
        sessions.put(id, DataSourceSession.builder()
                .descriptor(descriptor)
                .metadataTools(reader.metadataTools(content))
                .queryTools(queryTools)
                .build());
        return descriptor;
    }

    @Override
    public DataSourceDescriptor uploadDocument(MultipartFile file, @Nullable String customName) {
        return uploadDocumentWithLifecycle(file, customName, null);
    }

    @Override
    public DataSourceDescriptor uploadDocumentWithLifecycle(
            MultipartFile file, @Nullable String customName, @Nullable Consumer<UploadLifecycleEvent> lifecycleSink
    ) {
        if (file == null || file.isEmpty()) {
            emitLifecycle(lifecycleSink, UploadLifecycleEvent.Phase.FAILED, null, "document", 0, 0, 0, "Uploaded document must not be empty", null);
            throw new BadRequestException("Uploaded document must not be empty");
        }
        String originalFilename = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        String resolvedName = (customName == null || customName.isBlank()) ? originalFilename : customName.trim();
        DataSourceType type = detectType(originalFilename, file.getContentType());
        DataSourceId id = DataSourceId.generate();
        Instant now = Instant.now();
        DataSourceEntity entity = new DataSourceEntity();
        entity.setId(id.value());
        entity.setName(resolvedName);
        entity.setType(type);
        entity.setStatus(UploadLifecycleEvent.Phase.UPLOADING.name());
        entity.setSizeBytes(file.getSize());
        entity.setChunkCount(0);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        dataSourceRepository.save(entity);
        emitLifecycle(lifecycleSink, UploadLifecycleEvent.Phase.UPLOADING, id.value(), resolvedName, 10, 0, 0, "Uploading " + originalFilename, null);
        try {
            byte[] bytes = file.getBytes();
            DataSourceContent content = loadContent(type, resolvedName, originalFilename, bytes);

            entity.setStatus(UploadLifecycleEvent.Phase.INDEXING.name());
            entity.setSummary(content.summary());
            entity.setUpdatedAt(Instant.now());
            dataSourceRepository.save(entity);
            emitLifecycle(lifecycleSink, UploadLifecycleEvent.Phase.INDEXING, id.value(), resolvedName, 30, 0, 0, "Chunking and indexing into Qdrant", null);
            Map<String, String> sections = extractSections(content);
            int totalChunks = ragService.indexDocument(
                    id.value(),
                    resolvedName,
                    type,
                    sections,
                    (done, total) -> {
                        int pct = 30 + (int) Math.round(((double) done / Math.max(1, total)) * 55.0);
                        emitLifecycle(lifecycleSink, UploadLifecycleEvent.Phase.INDEXING, id.value(), resolvedName, pct, done, total,
                                "Indexed " + done + "/" + total + " chunks", null);
                    }
            );
            entity.setChunkCount(totalChunks);
            entity.setStatus(UploadLifecycleEvent.Phase.INDEXED.name());
            entity.setUpdatedAt(Instant.now());
            dataSourceRepository.save(entity);
            emitLifecycle(lifecycleSink, UploadLifecycleEvent.Phase.INDEXED, id.value(), resolvedName, 90, totalChunks, totalChunks,
                    "Indexed " + totalChunks + " chunks in Qdrant", null);
            Map<String, Object> metadata = new LinkedHashMap<>(content.metadata());
            metadata.put("chunkCount", totalChunks);
            metadata.put("status", UploadLifecycleEvent.Phase.UPLOADED.name());
            DataSourceDescriptor descriptor = DataSourceDescriptor.builder()
                    .id(id)
                    .name(resolvedName)
                    .type(type)
                    .summary(content.summary())
                    .metadata(metadata)
                    .attachedAt(now)
                    .build();
            ToolCallback[] metadataTools = resolveMetadataTools(type, content);
            ToolCallback[] queryTools = appendRagTool(id.value(), resolveQueryTools(type, content));
            sessions.put(id, DataSourceSession.builder()
                    .descriptor(descriptor)
                    .metadataTools(metadataTools)
                    .queryTools(queryTools)
                    .build());
            entity.setStatus(UploadLifecycleEvent.Phase.UPLOADED.name());
            entity.setUpdatedAt(Instant.now());
            dataSourceRepository.save(entity);
            emitLifecycle(lifecycleSink, UploadLifecycleEvent.Phase.UPLOADED, id.value(), resolvedName, 100, totalChunks, totalChunks,
                    "Upload and indexing completed", descriptor);
            return descriptor;
        } catch (IOException ex) {
            markFailed(entity, "Failed to read uploaded file: " + ex.getMessage(), lifecycleSink);
            throw new DataSourceOperationException("Failed to read uploaded file: " + originalFilename, ex);
        } catch (RuntimeException ex) {
            markFailed(entity, ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage(), lifecycleSink);
            throw ex;
        }
    }

    @Override
    public DataSourceSession requireSession(DataSourceId id) {
        DataSourceSession session = sessions.get(id);
        if (session == null) throw new ResourceNotFoundException("Datasource not found: " + id.value());
        return session;
    }

    @Override
    public DataSourceDescriptor getDescriptor(DataSourceId id) {
        return requireSession(id).descriptor();
    }

    @Override
    public List<DataSourceDescriptor> listAll() {
        return sessions.values()
                .stream()
                .map(DataSourceSession::descriptor)
                .sorted(Comparator.comparing(DataSourceDescriptor::attachedAt).reversed())
                .toList();
    }

    @Override
    public void remove(DataSourceId id) {
        DataSourceSession removed = sessions.remove(id);
        if (removed == null && !dataSourceRepository.existsById(id.value())) {
            throw new ResourceNotFoundException("Datasource not found: " + id.value());
        }
        try {
            ragService.deleteByDataSource(id.value());
        } catch (RuntimeException ex) {
            log.warn("[DATASOURCE] Failed to delete Qdrant vectors for {}: {}", id.value(), ex.getMessage());
        }
        dataSourceRepository.deleteById(id.value());
    }

    private static void emitLifecycle(
            @Nullable Consumer<UploadLifecycleEvent> sink, UploadLifecycleEvent.Phase phase,
            @Nullable String id, String name, int progress, int indexedChunks,
            int totalChunks, String message, @Nullable DataSourceDescriptor descriptor
    ) {
        if (sink != null) {
            sink.accept(UploadLifecycleEvent.builder()
                    .phase(phase)
                    .dataSourceId(id)
                    .name(name)
                    .progress(progress)
                    .indexedChunks(indexedChunks)
                    .totalChunks(totalChunks)
                    .message(message)
                    .descriptor(descriptor)
                    .build());
        }
    }

    private DataSourceType detectType(String originalFilename, @Nullable String contentType) {
        String lower = originalFilename.toLowerCase(Locale.ROOT);
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".json") || ct.contains("json")) return DataSourceType.JSON;
        if (lower.endsWith(".pdf") || ct.contains("pdf")) return DataSourceType.PDF;
        throw new BadRequestException(
                "Unsupported document type for '" + originalFilename + "'. Only JSON (.json) and PDF (.pdf) files are supported."
        );
    }

    private DataSourceContent loadContent(DataSourceType type, String name, String filename, byte[] bytes) {
        if (type == DataSourceType.JSON) {
            DataSourceReader<JsonDataSourceConfig, DataSourceContent> reader = registry.resolve(JsonDataSourceConfig.class);
            return reader.load(JsonDataSourceConfig.builder().name(name).content(bytes).originalFilename(filename).build());
        }
        DataSourceReader<PdfDataSourceConfig, DataSourceContent> reader = registry.resolve(PdfDataSourceConfig.class);
        return reader.load(PdfDataSourceConfig.builder().name(name).content(bytes).originalFilename(filename).build());
    }

    private Map<String, String> extractSections(DataSourceContent content) {
        Map<String, String> sections = new LinkedHashMap<>();
        if (content instanceof PdfDataSourceContent pdf) {
            for (int i = 0; i < pdf.pages().size(); i++) sections.put("pdf:page-" + (i + 1), pdf.pages().get(i));
        } else if (content instanceof JsonDataSourceContent json) {
            sections.put("json:$", json.root().toPrettyString());
        }
        return sections;
    }

    private ToolCallback[] resolveMetadataTools(DataSourceType type, DataSourceContent content) {
        if (type == DataSourceType.JSON) return registry.resolve(JsonDataSourceConfig.class).metadataTools(content);
        return registry.resolve(PdfDataSourceConfig.class).metadataTools(content);
    }

    private ToolCallback[] resolveQueryTools(DataSourceType type, DataSourceContent content) {
        if (type == DataSourceType.JSON) return registry.resolve(JsonDataSourceConfig.class).queryTools(content);
        return registry.resolve(PdfDataSourceConfig.class).queryTools(content);
    }

    private void markFailed(DataSourceEntity entity, String errorMessage, @Nullable Consumer<UploadLifecycleEvent> sink) {
        entity.setStatus(UploadLifecycleEvent.Phase.FAILED.name());
        entity.setErrorMessage(errorMessage.length() > 950 ? errorMessage.substring(0, 950) : errorMessage);
        entity.setUpdatedAt(Instant.now());
        dataSourceRepository.save(entity);
        emitLifecycle(sink, UploadLifecycleEvent.Phase.FAILED, entity.getId(), entity.getName(), 0, 0, 0, errorMessage, null);
    }

    private ToolCallback[] appendRagTool(String dataSourceId, ToolCallback[] existing) {
        List<ToolCallback> combined = new ArrayList<>(List.of(existing));
        combined.addAll(List.of(ToolCallbacks.from(new RagSearchTools(dataSourceId, ragService))));
        return combined.toArray(ToolCallback[]::new);
    }

    @PreDestroy
    public void clearAll() {
        sessions.clear();
    }

    public static class RagSearchTools {
        private final String dataSourceId;
        private final RagService ragService;

        public RagSearchTools(String dataSourceId, RagService ragService) {
            this.dataSourceId = dataSourceId;
            this.ragService = ragService;
        }

        @ToolDisplayName("Semantic RAG chunk search")
        @Tool(description = "Run hybrid Advanced RAG retrieval (query optimization + Qdrant vector search + reranking) on the attached document.")
        public List<RetrievedChunk> searchSemanticChunks(
                @ToolParam(description = "Focused natural-language query to retrieve relevant document chunks") String query
        ) {
            return ragService.retrieve(dataSourceId, query, null);
        }
    }
}
