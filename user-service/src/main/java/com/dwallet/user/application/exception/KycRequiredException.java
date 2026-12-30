package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class KycRequiredException extends BusinessException {

    public static final String MESSAGE = "Identity must be verified first";

    public KycRequiredException() {
        super(REJECTED, "KYC_REQUIRED", MESSAGE);
    }

}
