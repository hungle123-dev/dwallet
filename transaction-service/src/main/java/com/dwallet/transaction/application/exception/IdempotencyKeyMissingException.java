package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import static com.dwallet.common.exception.ErrorType.INVALID;

public final class IdempotencyKeyMissingException extends BusinessException {

    public static final String MESSAGE = "Header Idempotency-Key is required";

    public IdempotencyKeyMissingException() {
        super(INVALID, "IDEMPOTENCY_KEY_MISSING", MESSAGE);
    }

}
