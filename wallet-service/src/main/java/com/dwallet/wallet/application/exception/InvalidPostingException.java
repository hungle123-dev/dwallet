package com.dwallet.wallet.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.INVALID;

public final class InvalidPostingException extends BusinessException {

    public InvalidPostingException(String message) {
        super(INVALID, "VALIDATION_ERROR", message);
    }

}
