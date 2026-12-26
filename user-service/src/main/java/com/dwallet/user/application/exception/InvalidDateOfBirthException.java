package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.INVALID;

public final class InvalidDateOfBirthException extends BusinessException {

    public static final String MESSAGE = "Date of birth must be a past date after 1900";

    public InvalidDateOfBirthException() {
        super(INVALID, "VALIDATION_ERROR", MESSAGE);
    }

}
