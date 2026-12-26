package com.dwallet.wallet.application.exception;

import java.util.UUID;

import static java.lang.String.format;

public final class IdempotencyKeyReusedException extends WalletException {

    public static final String MESSAGE = "Reference %s was already used for a different posting";

    public IdempotencyKeyReusedException(UUID referenceId) {
        super("IDEMPOTENCY_KEY_REUSED", format(MESSAGE, referenceId));
    }

}
