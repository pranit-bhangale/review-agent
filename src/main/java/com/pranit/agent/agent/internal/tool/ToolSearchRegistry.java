package com.pranit.agent.agent.internal.tool;

import com.pranit.agent.agent.internal.advisor.ToolCallAdvisor;
import com.pranit.agent.shared.model.ToolDescriptor;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Lightweight, zero-dependency, thread-safe Tool Search index & display-name registry.
 *
 * <p>{@code ToolRegistry}: indexes Spring AI {@link ToolCallback}
 * definitions, resolves human-readable display names for {@link ToolCallAdvisor},
 * produces deterministic capability summaries, and ranks matching tools for a natural-language
 * query using normalized token overlap (so large toolsets stay token-efficient).
 */
@Component
public class ToolSearchRegistry {

    private final Map<String, IndexedTool> index = new ConcurrentHashMap<>();

    public List<ToolCallback> searchCallbacks(ToolCallback[] candidates, @Nullable String query, int maxResults) {
        if (candidates == null || candidates.length == 0) return List.of();
        indexAll(candidates);
        int limit = Math.max(1, maxResults);
        if (!StringUtils.hasText(query) || candidates.length <= limit)
            return Arrays.stream(candidates).limit(limit).toList();
        Set<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) return Arrays.stream(candidates).limit(limit).toList();
        List<IndexedTool> ranked = new ArrayList<>();
        for (ToolCallback callback : candidates) {
            ToolDefinition def = callback.getToolDefinition();
            if (!StringUtils.hasText(def.name())) continue;
            IndexedTool entry = index.get(def.name().trim());
            if (entry != null) ranked.add(entry);
        }
        return ranked.stream()
                .map(entry -> Map.entry(entry, score(entry.tokens(), queryTokens)))
                .sorted(Comparator.<Map.Entry<IndexedTool, Double>>comparingDouble(Map.Entry::getValue).reversed()
                        .thenComparing(e -> e.getKey().rawName()))
                .limit(limit)
                .map(e -> e.getKey().callback())
                .toList();
    }

    public void indexAll(ToolCallback[] callbacks) {
        if (callbacks == null) return;
        for (ToolCallback callback : callbacks) {
            if (callback == null) continue;
            ToolDefinition def = callback.getToolDefinition();
            if (!StringUtils.hasText(def.name())) continue;
            String rawName = def.name().trim();
            def.description();
            String description = def.description().trim();
            String displayName = humanize(rawName);
            Set<String> tokens = tokenize(rawName + " " + displayName + " " + description);
            index.put(rawName, new IndexedTool(rawName, displayName, description, tokens, callback));
        }
    }

    private static Set<String> tokenize(String text) {
        if (!StringUtils.hasText(text)) return Set.of();
        String normalized = text.replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        if (normalized.isEmpty()) return Set.of();
        return Arrays.stream(normalized.split("\\s+"))
                .filter(tok -> tok.length() >= 2)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static double score(Set<String> toolTokens, Set<String> queryTokens) {
        if (toolTokens.isEmpty() || queryTokens.isEmpty()) return 0.0;
        long matches = queryTokens.stream().filter(toolTokens::contains).count();
        return (double) matches / queryTokens.size();
    }

    public static String humanize(@Nullable String rawName) {
        if (!StringUtils.hasText(rawName)) return "Tool";
        String spaced = rawName.trim()
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim();
        if (spaced.isEmpty()) return "Tool";
        String lower = spaced.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    public List<ToolDescriptor> searchMetadata(@Nullable String query, int maxResults) {
        Set<String> queryTokens = tokenize(query == null ? "" : query);
        int limit = Math.max(1, maxResults);
        return index.values()
                .stream()
                .map(entry -> ToolDescriptor.builder()
                        .rawName(entry.rawName())
                        .displayName(entry.displayName())
                        .description(entry.description())
                        .score(queryTokens.isEmpty() ? 1.0 : score(entry.tokens(), queryTokens))
                        .build())
                .filter(desc -> queryTokens.isEmpty() || desc.score() > 0.0)
                .sorted(Comparator.comparingDouble(ToolDescriptor::score).reversed()
                        .thenComparing(ToolDescriptor::rawName))
                .limit(limit)
                .toList();
    }

    public String resolveDisplayName(@Nullable String rawToolName) {
        if (!StringUtils.hasText(rawToolName)) return "Tool";
        String trimmed = rawToolName.trim();
        IndexedTool entry = index.get(trimmed);
        return entry != null ? entry.displayName() : humanize(trimmed);
    }

    public Map<String, String> displayNames() {
        Map<String, String> result = new LinkedHashMap<>();
        index.keySet().stream().sorted().forEach(key -> result.put(key, index.get(key).displayName()));
        return result;
    }

    public String buildCapabilityList(ToolCallback[] callbacks) {
        if (callbacks == null || callbacks.length == 0) return "- No datasource tools are currently available.";
        indexAll(callbacks);
        Set<String> summaries = new TreeSet<>();
        for (ToolCallback callback : callbacks) {
            ToolDefinition def = callback.getToolDefinition();
            if (!StringUtils.hasText(def.name())) continue;
            IndexedTool entry = index.get(def.name().trim());
            if (entry != null) summaries.add(firstSentence(entry.description(), entry.displayName()));
        }
        return summaries.stream()
                .map(summary -> "- " + summary)
                .collect(Collectors.joining("\n"));
    }

    private static String firstSentence(String description, String fallback) {
        if (!StringUtils.hasText(description)) return fallback;
        return description.strip().lines()
                .map(String::trim)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(fallback);
    }

    private record IndexedTool(
            String rawName,
            String displayName,
            String description,
            Set<String> tokens,
            ToolCallback callback
    ) {
    }
}
