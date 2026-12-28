package com.pranit.agent.datasource.internal.json;

import com.pranit.agent.shared.annotation.ToolDisplayName;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class JsonReviewTools {

    private final JsonDataSourceContent content;
    private final int maxChunkChars;

    public JsonReviewTools(JsonDataSourceContent content, int maxChunkChars) {
        this.content = content;
        this.maxChunkChars = maxChunkChars;
    }

    public MetadataTools metadataTools() {
        return new MetadataTools();
    }

    public QueryTools queryTools() {
        return new QueryTools();
    }

    private void collectPaths(JsonNode node, String prefix, List<String> out, int depth) {
        if (out.size() >= 100 || depth > 5) return;
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = node.properties().iterator();
            while (it.hasNext() && out.size() < 100) {
                Map.Entry<String, JsonNode> entry = it.next();
                String childPath = prefix + "." + entry.getKey();
                out.add(childPath + " (" + entry.getValue().getNodeType() + ")");
                collectPaths(entry.getValue(), childPath, out, depth + 1);
            }
        } else if (node.isArray() && !node.isEmpty()) {
            collectPaths(node.get(0), prefix + "[0]", out, depth + 1);
        }
    }

    private void searchRecursive(JsonNode node, String path, String needle, List<String> matches) {
        if (matches.size() >= 25) return;
        if (node.isValueNode()) {
            String value = node.asString("");
            if (value.toLowerCase(Locale.ROOT).contains(needle) || path.toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(path + " = " + value);
            }
        } else if (node.isObject()) {
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                searchRecursive(entry.getValue(), path + "." + entry.getKey(), needle, matches);
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size() && matches.size() < 25; i++) {
                searchRecursive(node.get(i), path + "[" + i + "]", needle, matches);
            }
        }
    }

    private String truncate(String text) {
        if (text.length() <= maxChunkChars) {
            return text;
        }
        return text.substring(0, maxChunkChars) + "\n... [truncated, total " + text.length() + " chars]";
    }

    public class MetadataTools {
        @ToolDisplayName("Inspect JSON structure")
        @Tool(description = "Inspect the structure and top-level keys or array size of the attached JSON document.")
        public String describeJsonStructure() {
            JsonNode root = content.root();
            if (root.isObject()) {
                List<String> keys = new ArrayList<>(root.propertyNames());
                return "JSON Object '" + content.filename() + "' with keys: " + keys;
            }
            if (root.isArray()) {
                String sampleKeys = "";
                if (!root.isEmpty() && root.get(0).isObject()) {
                    List<String> keys = new ArrayList<>(root.get(0).propertyNames());
                    sampleKeys = ", first element keys: " + keys;
                }
                return "JSON Array '" + content.filename() + "' with " + root.size() + " elements" + sampleKeys;
            }
            return "JSON Value '" + content.filename() + "' of type " + root.getNodeType();
        }

        @ToolDisplayName("List JSON field paths")
        @Tool(description = "List all nested field paths present in the attached JSON document (up to 100 paths).")
        public List<String> listJsonPaths() {
            List<String> paths = new ArrayList<>();
            collectPaths(content.root(), "$", paths, 0);
            return paths;
        }
    }

    public class QueryTools {
        @ToolDisplayName("Read JSON path")
        @Tool(description = "Read a value at a dot-separated JSON path such as '$.items[0].name' or 'user.email'.")
        public String getJsonByPath(@ToolParam(description = "Dot path into the JSON document") String path) {
            if (path == null || path.isBlank() || path.equals("$")) {
                return truncate(content.root().toPrettyString());
            }
            String normalized = path.startsWith("$.") ? path.substring(2) : (path.startsWith("$") ? path.substring(1) : path);
            JsonNode current = content.root();
            for (String segment : normalized.split("\\.")) {
                if (segment.isBlank()) continue;
                int bracketStart = segment.indexOf('[');
                if (bracketStart >= 0 && segment.endsWith("]")) {
                    String field = segment.substring(0, bracketStart);
                    int idx = Integer.parseInt(segment.substring(bracketStart + 1, segment.length() - 1));
                    if (!field.isEmpty()) {
                        current = current.path(field);
                    }
                    current = current.path(idx);
                } else {
                    current = current.path(segment);
                }
                if (current.isMissingNode()) {
                    return "No node found at path: " + path;
                }
            }
            return truncate(current.toPrettyString());
        }

        @ToolDisplayName("Search JSON content")
        @Tool(description = "Search the attached JSON document for entries or values containing a keyword (case-insensitive).")
        public List<String> searchJson(@ToolParam(description = "Keyword to search for") String keyword) {
            if (keyword == null || keyword.isBlank()) {
                return List.of("Keyword must not be blank");
            }
            String needle = keyword.toLowerCase(Locale.ROOT);
            List<String> matches = new ArrayList<>();
            searchRecursive(content.root(), "$", needle, matches);
            return matches.isEmpty() ? List.of("No matches found for: " + keyword) : matches;
        }
    }
}
