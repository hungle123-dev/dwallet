package com.dwallet.wallet.application.exception;

import java.util.UUID;

import static java.lang.String.format;

public final class WalletLockedException extends WalletException {

    public static final String MESSAGE = "Account %s is locked";

    public WalletLockedException(UUID accountId) {
        super("WALLET_LOCKED", format(MESSAGE, accountId));
    }

}
