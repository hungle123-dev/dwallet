package com.dwallet.wallet.application.exception;

import java.util.UUID;

import static java.lang.String.format;

public final class InsufficientFundsException extends WalletException {

    public static final String MESSAGE = "Account %s does not have enough balance";

    public InsufficientFundsException(UUID accountId) {
        super("INSUFFICIENT_FUNDS", format(MESSAGE, accountId));
    }

}
