package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class NameVerifiedException extends BusinessException {

    public static final String MESSAGE = "Name was verified and can no longer be changed";

    public NameVerifiedException() {
        super(REJECTED, "NAME_VERIFIED", MESSAGE);
    }

}
