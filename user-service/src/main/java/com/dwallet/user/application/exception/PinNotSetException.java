package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class PinNotSetException extends BusinessException {

    public static final String MESSAGE = "Transaction PIN has not been set";

    public PinNotSetException() {
        super(REJECTED, "PIN_NOT_SET", MESSAGE);
    }

}
