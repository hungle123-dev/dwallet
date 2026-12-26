package com.dwallet.wallet.application.exception;

import java.util.UUID;

import static java.lang.String.format;

public final class WalletNotFoundException extends WalletException {

    public static final String MESSAGE = "User %s does not have a wallet yet";

    public WalletNotFoundException(UUID ownerId) {
        super("WALLET_NOT_FOUND", format(MESSAGE, ownerId));
    }

}
