package com.pranit.agent.datasource.internal.pdf;

import com.pranit.agent.datasource.exception.DataSourceOperationException;
import com.pranit.agent.datasource.model.DataSourceProperties;
import com.pranit.agent.datasource.model.PdfDataSourceConfig;
import com.pranit.agent.shared.contract.DataSourceReader;
import com.pranit.agent.shared.model.DataSourceType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class PdfDataSourceReader implements DataSourceReader<PdfDataSourceConfig, PdfDataSourceContent> {

    private final DataSourceProperties properties;

    public PdfDataSourceReader(DataSourceProperties properties) {
        this.properties = properties;
    }

    @Override
    public DataSourceType supports() {
        return DataSourceType.PDF;
    }

    @Override
    public Class<PdfDataSourceConfig> configType() {
        return PdfDataSourceConfig.class;
    }

    @Override
    public PdfDataSourceContent load(PdfDataSourceConfig config) {
        try (PDDocument document = Loader.loadPDF(config.content())) {
            int totalPages = document.getNumberOfPages();
            int pagesToRead = Math.min(totalPages, properties.maxPdfPages());
            PDFTextStripper stripper = new PDFTextStripper();
            List<String> pages = new ArrayList<>(pagesToRead);
            int totalChars = 0;
            for (int page = 1; page <= pagesToRead; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(document);
                pages.add(text);
                totalChars += text.length();
            }
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("filename", config.originalFilename());
            metadata.put("sizeBytes", config.content().length);
            metadata.put("pageCount", totalPages);
            metadata.put("indexedPages", pagesToRead);
            metadata.put("totalChars", totalChars);
            String summary = "PDF document with " + totalPages + " pages (" + config.originalFilename() + ")";
            return PdfDataSourceContent.builder()
                    .filename(config.originalFilename())
                    .pages(pages)
                    .summary(summary)
                    .metadata(metadata)
                    .build();
        } catch (IOException ex) {
            throw new DataSourceOperationException("Failed to parse PDF document: " + config.originalFilename(), ex);
        }
    }

    @Override
    public ToolCallback[] metadataTools(PdfDataSourceContent content) {
        return ToolCallbacks.from(new PdfReviewTools(content, properties.maxChunkChars()).metadataTools());
    }

    @Override
    public ToolCallback[] queryTools(PdfDataSourceContent content) {
        return ToolCallbacks.from(new PdfReviewTools(content, properties.maxChunkChars()).queryTools());
    }
}
