package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.CONFLICT;

public final class EmailTakenException extends BusinessException {

    public static final String MESSAGE = "Email belongs to another user";

    public EmailTakenException() {
        super(CONFLICT, "EMAIL_TAKEN", MESSAGE);
    }

}
