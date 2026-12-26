package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.CONFLICT;

public final class PhoneNumberTakenException extends BusinessException {

    public static final String MESSAGE = "Phone number belongs to another user";

    public PhoneNumberTakenException() {
        super(CONFLICT, "PHONE_NUMBER_TAKEN", MESSAGE);
    }

}
