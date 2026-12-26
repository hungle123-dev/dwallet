package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.util.Map;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class InvalidPinException extends BusinessException {

    public static final String MESSAGE = "PIN is not correct";

    public InvalidPinException(int remainingAttempts) {
        super(REJECTED, "INVALID_PIN", MESSAGE, Map.of("remainingAttempts", remainingAttempts));
    }

}
