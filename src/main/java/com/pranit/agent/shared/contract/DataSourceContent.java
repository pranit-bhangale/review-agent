package com.pranit.agent.shared.contract;

import com.pranit.agent.shared.model.DataSourceType;

import java.util.Map;

public interface DataSourceContent {

    DataSourceType type();

    String summary();

    Map<String, Object> metadata();
}
