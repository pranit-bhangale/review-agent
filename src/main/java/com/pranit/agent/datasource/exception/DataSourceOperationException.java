package com.pranit.agent.datasource.exception;

import com.pranit.agent.shared.exception.DataSourceAccessException;

public class DataSourceOperationException extends DataSourceAccessException {

    public DataSourceOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
