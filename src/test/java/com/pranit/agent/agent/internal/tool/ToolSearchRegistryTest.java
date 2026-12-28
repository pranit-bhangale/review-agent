package com.pranit.agent.agent.internal.tool;

import com.pranit.agent.datasource.internal.json.JsonDataSourceContent;
import com.pranit.agent.datasource.internal.json.JsonReviewTools;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolSearchRegistryTest {

    @Test
    void ranksMatchingToolsAndBuildsCapabilityList() {
        var content = JsonDataSourceContent.builder()
                .filename("sample.json")
                .root(new ObjectMapper().readTree("{\"status\":\"ok\"}"))
                .summary("sample")
                .metadata(Map.of())
                .build();
        var reviewTools = new JsonReviewTools(content, 4000);
        ToolCallback[] callbacks = ToolCallbacks.from(reviewTools.metadataTools(), reviewTools.queryTools());

        var registry = new ToolSearchRegistry();
        var ranked = registry.searchCallbacks(callbacks, "search keyword in json", 2);

        assertEquals(2, ranked.size());
        assertEquals("searchJson", ranked.getFirst().getToolDefinition().name());
        assertEquals("Search json", registry.resolveDisplayName("searchJson"));

        String capabilities = registry.buildCapabilityList(callbacks);
        assertFalse(capabilities.isBlank());
        assertTrue(capabilities.contains("Search"));
    }

    @Test
    void humanizesCamelAndSnakeCaseToolNames() {
        assertEquals("Search json content", ToolSearchRegistry.humanize("searchJsonContent"));
        assertEquals("Get pdf outline", ToolSearchRegistry.humanize("get_pdf_outline"));
    }
}
