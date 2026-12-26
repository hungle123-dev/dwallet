package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.NOT_FOUND;

public final class NotOnboardedException extends BusinessException {

    public static final String MESSAGE = "Profile has not been created yet";

    public NotOnboardedException() {
        super(NOT_FOUND, "NOT_ONBOARDED", MESSAGE);
    }

}
