package com.dwallet.payment.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.util.UUID;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class IdempotencyKeyReusedException extends BusinessException {

    public static final String MESSAGE = "Transaction %s already has a payment with another amount";

    public IdempotencyKeyReusedException(UUID transactionId) {
        super(REJECTED, "IDEMPOTENCY_KEY_REUSED", MESSAGE.formatted(transactionId));
    }

}
