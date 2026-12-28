package com.pranit.agent.datasource.internal.json;

import com.pranit.agent.datasource.model.DataSourceProperties;
import com.pranit.agent.datasource.model.JsonDataSourceConfig;
import com.pranit.agent.shared.contract.DataSourceReader;
import com.pranit.agent.shared.model.DataSourceType;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class JsonDataSourceReader implements DataSourceReader<JsonDataSourceConfig, JsonDataSourceContent> {

    private final ObjectMapper objectMapper;
    private final DataSourceProperties properties;
    
    @Override
    public DataSourceType supports() {
        return DataSourceType.JSON;
    }

    @Override
    public Class<JsonDataSourceConfig> configType() {
        return JsonDataSourceConfig.class;
    }

    @Override
    public JsonDataSourceContent load(JsonDataSourceConfig config) {
        JsonNode root = objectMapper.readTree(config.content());
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("filename", config.originalFilename());
        metadata.put("sizeBytes", config.content().length);
        metadata.put("rootType", root.getNodeType().name());
        String summary;
        if (root.isArray()) {
            metadata.put("elementCount", root.size());
            summary = "JSON array with " + root.size() + " elements (" + config.originalFilename() + ")";
        } else if (root.isObject()) {
            metadata.put("topLevelKeys", root.propertyNames());
            summary = "JSON object with " + root.size() + " top-level fields (" + config.originalFilename() + ")";
        } else {
            summary = "JSON value of type " + root.getNodeType() + " (" + config.originalFilename() + ")";
        }
        return JsonDataSourceContent.builder()
                .filename(config.originalFilename())
                .root(root)
                .summary(summary)
                .metadata(metadata)
                .build();
    }

    @Override
    public ToolCallback[] metadataTools(JsonDataSourceContent content) {
        return ToolCallbacks.from(new JsonReviewTools(content, properties.maxChunkChars()).metadataTools());
    }

    @Override
    public ToolCallback[] queryTools(JsonDataSourceContent content) {
        return ToolCallbacks.from(new JsonReviewTools(content, properties.maxChunkChars()).queryTools());
    }
}
