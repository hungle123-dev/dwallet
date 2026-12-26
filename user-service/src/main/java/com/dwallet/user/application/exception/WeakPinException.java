package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class WeakPinException extends BusinessException {

    public static final String MESSAGE = "PIN is too easy to guess";

    public WeakPinException() {
        super(REJECTED, "WEAK_PIN", MESSAGE);
    }

}
