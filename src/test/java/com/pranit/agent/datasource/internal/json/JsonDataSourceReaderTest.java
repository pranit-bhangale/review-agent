package com.pranit.agent.datasource.internal.json;

import com.pranit.agent.datasource.model.DataSourceProperties;
import com.pranit.agent.datasource.model.JsonDataSourceConfig;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonDataSourceReaderTest {

    @Test
    void loadsJsonAndSupportsPathAndSearchTools() {
        String sample = """
                {
                  "service": "review-agent",
                  "items": [
                    { "id": 1, "status": "APPROVED", "score": 92 },
                    { "id": 2, "status": "PENDING", "score": 61 }
                  ]
                }
                """;
        var reader = new JsonDataSourceReader(
                new ObjectMapper(),
                DataSourceProperties.builder().maxChunkChars(4000).maxPdfPages(200).build()
        );
        var content = reader.load(JsonDataSourceConfig.builder()
                .name("sample")
                .content(sample.getBytes(StandardCharsets.UTF_8))
                .originalFilename("sample.json")
                .build());

        var tools = new JsonReviewTools(content, 4000);
        assertTrue(tools.metadataTools().describeJsonStructure().contains("service"));
        assertEquals("92", tools.queryTools().getJsonByPath("$.items[0].score"));
        assertTrue(tools.queryTools().searchJson("APPROVED").getFirst().contains("APPROVED"));
    }
}
