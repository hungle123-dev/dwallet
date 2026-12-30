package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class KycRequiredException extends BusinessException {

    public static final String MESSAGE = "Identity must be verified before sending money";

    public KycRequiredException() {
        super(REJECTED, "KYC_REQUIRED", MESSAGE);
    }

}
