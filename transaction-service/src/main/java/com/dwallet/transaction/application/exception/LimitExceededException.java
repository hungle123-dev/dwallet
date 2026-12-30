package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class LimitExceededException extends BusinessException {

    public static final String PER_TRANSACTION = "Amount is over the limit for one transfer";

    public static final String DAILY = "Amount is over what is left of today's limit";

    public static final String MONTHLY = "Amount is over what is left of this month's limit";

    public LimitExceededException(String message) {
        super(REJECTED, "LIMIT_EXCEEDED", message);
    }

}
