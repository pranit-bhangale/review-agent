package com.pranit.agent.datasource.internal;

import com.pranit.agent.shared.contract.DataSourceConfig;
import com.pranit.agent.shared.contract.DataSourceContent;
import com.pranit.agent.shared.contract.DataSourceReader;
import com.pranit.agent.shared.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DataSourceReaderRegistry {

    private final Map<Class<?>, DataSourceReader<?, ?>> byConfigType = new ConcurrentHashMap<>();

    public DataSourceReaderRegistry(List<DataSourceReader<?, ?>> readers) {
        for (DataSourceReader<?, ?> reader : readers) {
            byConfigType.put(reader.configType(), reader);
        }
    }

    @SuppressWarnings("unchecked")
    public <C extends DataSourceConfig, D extends DataSourceContent> DataSourceReader<C, D> resolve(Class<C> configType) {
        DataSourceReader<?, ?> reader = byConfigType.get(configType);
        if (reader == null) {
            throw new BadRequestException("No DataSourceReader registered for config type: " + configType.getSimpleName());
        }
        return (DataSourceReader<C, D>) reader;
    }
}
