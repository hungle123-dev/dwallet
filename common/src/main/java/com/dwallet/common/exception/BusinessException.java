package com.dwallet.common.exception;

import lombok.Getter;

@Getter
public abstract class BusinessException extends RuntimeException {

    private final ErrorType type;

    private final String code;

    protected BusinessException(ErrorType type, String code, String message) {
        super(message);
        this.type = type;
        this.code = code;
    }

}
