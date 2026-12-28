package com.pranit.agent.datasource.api;

import com.pranit.agent.datasource.model.DataSourceSession;
import com.pranit.agent.rag.model.UploadLifecycleEvent;
import com.pranit.agent.shared.contract.DataSourceConfig;
import com.pranit.agent.shared.model.DataSourceDescriptor;
import com.pranit.agent.shared.model.DataSourceId;
import org.jspecify.annotations.Nullable;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.function.Consumer;

public interface DataSourceService {

    <C extends DataSourceConfig> DataSourceDescriptor attach(C config);

    DataSourceDescriptor uploadDocument(MultipartFile file, @Nullable String customName);

    DataSourceDescriptor uploadDocumentWithLifecycle(
            MultipartFile file, @Nullable String customName, @Nullable Consumer<UploadLifecycleEvent> lifecycleSink
    );

    DataSourceSession requireSession(DataSourceId id);

    DataSourceDescriptor getDescriptor(DataSourceId id);

    List<DataSourceDescriptor> listAll();

    void remove(DataSourceId id);
}
