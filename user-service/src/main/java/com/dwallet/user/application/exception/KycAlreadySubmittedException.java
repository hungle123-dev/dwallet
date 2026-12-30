package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;
import com.dwallet.user.application.domain.model.KycStatus;

import static com.dwallet.common.exception.ErrorType.CONFLICT;
import static java.lang.String.format;

public final class KycAlreadySubmittedException extends BusinessException {

    public static final String MESSAGE = "KYC cannot be submitted when it is %s";

    public KycAlreadySubmittedException(KycStatus status) {
        super(CONFLICT, "INVALID_STATE_TRANSITION", format(MESSAGE, status));
    }

}
