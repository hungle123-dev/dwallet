package com.dwallet.wallet.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.util.UUID;

import static com.dwallet.common.exception.ErrorType.REJECTED;
import static java.lang.String.format;

public final class InsufficientFundsException extends BusinessException {

    public static final String MESSAGE = "Account %s does not have enough balance";

    public InsufficientFundsException(UUID accountId) {
        super(REJECTED, "INSUFFICIENT_FUNDS", format(MESSAGE, accountId));
    }

}
