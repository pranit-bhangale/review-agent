package com.pranit.agent.shared.exception;

import org.springframework.http.HttpStatus;

public class DataSourceAccessException extends ReviewAgentException {

    public DataSourceAccessException(String message) {
        super(HttpStatus.BAD_REQUEST, "DATASOURCE_ACCESS_ERROR", message);
    }

    public DataSourceAccessException(String message, Throwable cause) {
        super(HttpStatus.BAD_REQUEST, "DATASOURCE_ACCESS_ERROR", message, cause);
    }
}
