package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.INVALID;

public final class InvalidTransactionQueryException extends BusinessException {

    public InvalidTransactionQueryException(String message) {
        super(INVALID, "VALIDATION_ERROR", message);
    }

}
