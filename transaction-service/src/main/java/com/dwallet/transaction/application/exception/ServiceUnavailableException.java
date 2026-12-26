package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import static com.dwallet.common.exception.ErrorType.UNAVAILABLE;

public final class ServiceUnavailableException extends BusinessException {

    public ServiceUnavailableException(String service, Throwable cause) {
        super(UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", "Service is busy, please try again");
        initCause(new IllegalStateException(service + " did not answer as expected", cause));
    }

}
