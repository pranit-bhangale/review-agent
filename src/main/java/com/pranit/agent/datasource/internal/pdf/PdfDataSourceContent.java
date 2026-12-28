package com.pranit.agent.datasource.internal.pdf;

import com.pranit.agent.shared.contract.DataSourceContent;
import com.pranit.agent.shared.model.DataSourceType;
import lombok.Builder;

import java.util.List;
import java.util.Map;

@Builder
public record PdfDataSourceContent(
        String filename,
        List<String> pages,
        String summary,
        Map<String, Object> metadata
) implements DataSourceContent {

    public PdfDataSourceContent {
        pages = List.copyOf(pages);
    }

    @Override
    public DataSourceType type() {
        return DataSourceType.PDF;
    }
}
