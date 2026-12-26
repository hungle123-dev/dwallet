package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class IdempotencyKeyReusedException extends BusinessException {

    public static final String MESSAGE = "Idempotency-Key was already used for a different request";

    public IdempotencyKeyReusedException() {
        super(REJECTED, "IDEMPOTENCY_KEY_REUSED", MESSAGE);
    }

}
