package com.dwallet.payment.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.NOT_FOUND;

public final class SessionNotFoundException extends BusinessException {

    public static final String MESSAGE = "Checkout session is not known";

    public SessionNotFoundException() {
        super(NOT_FOUND, "RESOURCE_NOT_FOUND", MESSAGE);
    }

}
