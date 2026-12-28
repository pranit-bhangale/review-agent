package com.pranit.agent.datasource.internal.pdf;

import com.pranit.agent.shared.annotation.ToolDisplayName;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PdfReviewTools {

    private final PdfDataSourceContent content;
    private final int maxChunkChars;

    public PdfReviewTools(PdfDataSourceContent content, int maxChunkChars) {
        this.content = content;
        this.maxChunkChars = maxChunkChars;
    }

    public MetadataTools metadataTools() {
        return new MetadataTools();
    }

    public QueryTools queryTools() {
        return new QueryTools();
    }

    public class MetadataTools {
        @ToolDisplayName("Get PDF outline")
        @Tool(description = "Get an outline of the attached PDF document including page count and first-line previews.")
        public String getPdfOutline() {
            StringBuilder sb = new StringBuilder();
            sb.append("PDF '").append(content.filename()).append("' with ").append(content.pages().size()).append(" pages:\n");
            int previewPages = Math.min(content.pages().size(), 15);
            for (int i = 0; i < previewPages; i++) {
                String text = content.pages().get(i).strip();
                String preview = text.length() > 140 ? text.substring(0, 140) + "..." : text;
                sb.append("Page ").append(i + 1).append(": ").append(preview.replace('\n', ' ')).append('\n');
            }
            return sb.toString();
        }
    }

    public class QueryTools {
        @ToolDisplayName("Read PDF pages")
        @Tool(description = "Read the text of a 1-based page range from the attached PDF document.")
        public String readPdfPages(
                @ToolParam(description = "Starting page number (1-based)") int fromPage,
                @ToolParam(description = "Ending page number (inclusive, 1-based)") int toPage
        ) {
            int total = content.pages().size();
            if (total == 0) {
                return "PDF has no readable pages.";
            }
            int start = Math.max(1, fromPage);
            int end = Math.clamp(toPage, start, total);
            StringBuilder sb = new StringBuilder();
            for (int p = start; p <= end; p++) {
                sb.append("--- Page ").append(p).append(" ---\n");
                sb.append(content.pages().get(p - 1)).append('\n');
                if (sb.length() >= maxChunkChars) {
                    return sb.substring(0, maxChunkChars) + "\n... [truncated]";
                }
            }
            return sb.toString();
        }

        @ToolDisplayName("Search PDF content")
        @Tool(description = "Search the attached PDF document for pages containing a keyword (case-insensitive).")
        public List<String> searchPdf(@ToolParam(description = "Keyword to search for") String keyword) {
            if (keyword == null || keyword.isBlank()) {
                return List.of("Keyword must not be blank");
            }
            String needle = keyword.toLowerCase(Locale.ROOT);
            List<String> hits = new ArrayList<>();
            for (int i = 0; i < content.pages().size() && hits.size() < 20; i++) {
                String page = content.pages().get(i);
                int idx = page.toLowerCase(Locale.ROOT).indexOf(needle);
                if (idx >= 0) {
                    int from = Math.max(0, idx - 80);
                    int to = Math.min(page.length(), idx + needle.length() + 120);
                    hits.add("Page " + (i + 1) + ": ..." + page.substring(from, to).replace('\n', ' ') + "...");
                }
            }
            return hits.isEmpty() ? List.of("No matches found for: " + keyword) : hits;
        }
    }
}
