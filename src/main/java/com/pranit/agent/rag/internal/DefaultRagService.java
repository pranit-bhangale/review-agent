package com.pranit.agent.rag.internal;

import com.pranit.agent.rag.api.RagService;
import com.pranit.agent.rag.model.RagOptions;
import com.pranit.agent.rag.model.RagProperties;
import com.pranit.agent.rag.model.RetrievedChunk;
import com.pranit.agent.shared.model.DataSourceType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * Advanced RAG pipeline backed by Qdrant {@link VectorStore}:
 * <ol>
 *   <li>Chunking: overlapping sliding-window chunks preserving exact citations.</li>
 *   <li>Indexing: batched upserts into Qdrant with live progress callbacks.</li>
 *   <li>Pre-retrieval: stop-word removal & query normalization (optional, server-defaulted).</li>
 *   <li>Retrieval: Qdrant similarity search filtered strictly by {@code datasourceId}.</li>
 *   <li>Post-retrieval: hybrid reranking (vector score + lexical overlap + exact phrase boost) + dedup.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DefaultRagService extends AbstractDocumentIngestionTemplate implements RagService {

    private static final int BATCH_SIZE = 32;
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
            "what", "which", "when", "where", "who", "how", "why", "can", "could", "should",
            "into", "about", "please", "give", "show", "tell", "find", "list", "all"
    );

    private final VectorStore vectorStore;
    private final RagProperties properties;

    @Override
    public int indexDocument(
            String dataSourceId,
            String sourceName,
            DataSourceType sourceType,
            Map<String, String> sectionsByCitation,
            @Nullable BiConsumer<Integer, Integer> onBatchProgress
    ) {
        int total = ingest(
                dataSourceId,
                sourceName,
                sourceType,
                sectionsByCitation,
                properties.chunkSize(),
                properties.chunkOverlap(),
                onBatchProgress
        );
        log.info("[RAG] Indexed {} TokenTextSplitter chunks into Qdrant for datasourceId={} ({})", total, dataSourceId, sourceName);
        return total;
    }

    @Override
    protected int storeChunks(
            List<Document> taggedDocs,
            @Nullable BiConsumer<Integer, Integer> onBatchProgress
    ) {
        int total = taggedDocs.size();
        if (total == 0) {
            return 0;
        }
        int indexed = 0;
        for (int start = 0; start < total; start += BATCH_SIZE) {
            int end = Math.min(total, start + BATCH_SIZE);
            vectorStore.add(taggedDocs.subList(start, end));
            indexed = end;
            if (onBatchProgress != null) {
                onBatchProgress.accept(indexed, total);
            }
        }
        return total;
    }

    @Override
    public List<RetrievedChunk> retrieve(String dataSourceId, String query, @Nullable RagOptions options) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }
        RagOptions effective = options == null ? RagOptions.defaults() : options;
        int topK = effective.topK() != null && effective.topK() > 0 ? effective.topK() : properties.topK();
        int rerankTopK = effective.rerankTopK() != null && effective.rerankTopK() > 0
                ? effective.rerankTopK()
                : properties.rerankTopK();
        double threshold = effective.similarityThreshold() != null && effective.similarityThreshold() > 0.0
                ? effective.similarityThreshold()
                : properties.similarityThreshold();
        boolean rerank = effective.rerankEnabled() != null ? effective.rerankEnabled() : properties.rerankEnabled();
        boolean optimize = effective.queryOptimizationEnabled() != null
                ? effective.queryOptimizationEnabled()
                : properties.queryOptimizationEnabled();

        // 1. Pre-retrieval query optimization
        String searchQuery = optimize ? optimizeQuery(query) : query.trim();

        // 2. Vector retrieval filtered by datasourceId
        FilterExpressionBuilder filter = new FilterExpressionBuilder();
        SearchRequest searchRequest = SearchRequest.builder()
                .query(searchQuery)
                .topK(topK)
                .similarityThreshold(threshold)
                .filterExpression(filter.eq("datasourceId", dataSourceId).build())
                .build();

        List<Document> results = vectorStore.similaritySearch(searchRequest);
        if (results.isEmpty()) {
            return List.of();
        }

        // 3. Map + optional post-retrieval hybrid reranking & deduplication
        Set<String> queryTerms = tokenize(query);
        String lowerPhrase = query.trim().toLowerCase(Locale.ROOT);
        Set<String> seenContent = new LinkedHashSet<>();
        List<RetrievedChunk> chunks = new ArrayList<>();

        for (Document doc : results) {
            String content = doc.getText() == null ? "" : doc.getText().trim();
            if (content.isEmpty() || !seenContent.add(normalizeFingerprint(content))) {
                continue;
            }
            double vectorScore = doc.getScore() == null ? 0.0 : doc.getScore();
            double rerankScore = rerank
                    ? computeHybridScore(vectorScore, content, queryTerms, lowerPhrase)
                    : vectorScore;
            Object citationObj = doc.getMetadata().get("citation");
            String citation = citationObj != null ? citationObj.toString() : "qdrant:" + doc.getId();

            chunks.add(RetrievedChunk.builder()
                    .id(doc.getId())
                    .citation(citation)
                    .content(content)
                    .vectorScore(round4(vectorScore))
                    .rerankScore(round4(rerankScore))
                    .metadata(doc.getMetadata())
                    .build());
        }

        return chunks.stream()
                .sorted(Comparator.comparingDouble(RetrievedChunk::rerankScore).reversed())
                .limit(rerankTopK)
                .toList();
    }

    @Override
    public void deleteByDataSource(String dataSourceId) {
        FilterExpressionBuilder filter = new FilterExpressionBuilder();
        vectorStore.delete(filter.eq("datasourceId", dataSourceId).build());
        log.info("[RAG] Deleted Qdrant chunks for datasourceId={}", dataSourceId);
    }

    static String optimizeQuery(String raw) {
        String cleaned = raw.trim().replaceAll("\\s+", " ");
        Set<String> tokens = tokenize(cleaned);
        if (tokens.isEmpty()) {
            return cleaned;
        }
        return String.join(" ", tokens);
    }

    private static Set<String> tokenize(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(tok -> tok.length() >= 3 && !STOP_WORDS.contains(tok))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String normalizeFingerprint(String content) {
        String compact = content.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        return compact.length() > 160 ? compact.substring(0, 160) : compact;
    }

    private static double computeHybridScore(
            double vectorScore,
            String content,
            Set<String> queryTerms,
            String lowerPhrase
    ) {
        String lowerContent = content.toLowerCase(Locale.ROOT);
        double lexicalOverlap = 0.0;
        if (!queryTerms.isEmpty()) {
            long matched = queryTerms.stream().filter(lowerContent::contains).count();
            lexicalOverlap = (double) matched / queryTerms.size();
        }
        double phraseBoost = lowerPhrase.length() >= 4 && lowerContent.contains(lowerPhrase) ? 1.0 : 0.0;
        return (vectorScore * 0.65) + (lexicalOverlap * 0.25) + (phraseBoost * 0.10);
    }

    private static double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
