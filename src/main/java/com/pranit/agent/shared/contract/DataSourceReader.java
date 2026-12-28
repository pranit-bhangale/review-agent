package com.pranit.agent.shared.contract;

import com.pranit.agent.shared.model.DataSourceType;
import org.springframework.ai.tool.ToolCallback;

public interface DataSourceReader<C extends DataSourceConfig, D extends DataSourceContent> {

    DataSourceType supports();

    Class<C> configType();

    D load(C config);

    ToolCallback[] metadataTools(D content);

    ToolCallback[] queryTools(D content);
}
