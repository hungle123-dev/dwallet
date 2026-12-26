package com.dwallet.common.exception;

import lombok.Getter;

import java.util.Map;

@Getter
public abstract class BusinessException extends RuntimeException {

    private final ErrorType type;

    private final String code;

    //trường thêm vào Problem Details, ví dụ số lần còn được thử
    private final Map<String, Object> properties;

    protected BusinessException(ErrorType type, String code, String message) {
        this(type, code, message, Map.of());
    }

    protected BusinessException(ErrorType type, String code, String message, Map<String, Object> properties) {
        super(message);
        this.type = type;
        this.code = code;
        this.properties = properties;
    }

}
