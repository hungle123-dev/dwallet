package com.dwallet.wallet.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.util.UUID;

import static com.dwallet.common.exception.ErrorType.REJECTED;
import static java.lang.String.format;

public final class IdempotencyKeyReusedException extends BusinessException {

    public static final String MESSAGE = "Reference %s was already used for a different posting";

    public IdempotencyKeyReusedException(UUID referenceId) {
        super(REJECTED, "IDEMPOTENCY_KEY_REUSED", format(MESSAGE, referenceId));
    }

}
