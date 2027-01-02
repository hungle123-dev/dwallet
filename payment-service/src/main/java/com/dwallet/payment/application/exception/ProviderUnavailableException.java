package com.dwallet.payment.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.UNAVAILABLE;

public final class ProviderUnavailableException extends BusinessException {

    public ProviderUnavailableException(Throwable cause) {
        super(UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", "Payment provider is busy, please try again");
        initCause(cause);
    }

}
