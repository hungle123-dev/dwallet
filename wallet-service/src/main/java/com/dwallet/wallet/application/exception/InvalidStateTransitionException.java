package com.dwallet.wallet.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.util.UUID;

import static com.dwallet.common.exception.ErrorType.CONFLICT;
import static java.lang.String.format;

public final class InvalidStateTransitionException extends BusinessException {

    public static final String MESSAGE = "Withdrawal %s has no held money to release or settle";

    public InvalidStateTransitionException(UUID referenceId) {
        super(CONFLICT, "INVALID_STATE_TRANSITION", format(MESSAGE, referenceId));
    }

}
