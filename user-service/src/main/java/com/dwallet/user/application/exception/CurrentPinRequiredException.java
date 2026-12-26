package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.INVALID;

public final class CurrentPinRequiredException extends BusinessException {

    public static final String MESSAGE = "currentPin is required to change the PIN";

    public CurrentPinRequiredException() {
        super(INVALID, "VALIDATION_ERROR", MESSAGE);
    }

}
