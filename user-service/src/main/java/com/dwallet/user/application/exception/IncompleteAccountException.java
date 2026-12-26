package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.INVALID;

public final class IncompleteAccountException extends BusinessException {

    public static final String MESSAGE = "Account must have an email and a phone number";

    public IncompleteAccountException() {
        super(INVALID, "VALIDATION_ERROR", MESSAGE);
    }

}
