package com.work.project.exception;

import lombok.Getter;

import static java.lang.String.format;

@Getter
public class MonitorException extends RuntimeException {

    private static final String MONITOR_EXCEPTION_MESSAGE_TEMPLATE = "%s - %s";

    private final MonitorExceptionType monitorExceptionType;

    public MonitorException(String message) {
        super(message);
        this.monitorExceptionType = MonitorExceptionType.GENERIC_ERROR;
    }

    public MonitorException(String message, MonitorExceptionType exceptionType) {
        super(getExceptionMessage(exceptionType, message));
        this.monitorExceptionType = exceptionType;
    }

    private static String getExceptionMessage(MonitorExceptionType exceptionType, String message) {
        return format(MONITOR_EXCEPTION_MESSAGE_TEMPLATE, exceptionType, message);
    }
}
