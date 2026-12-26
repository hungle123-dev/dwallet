package com.dwallet.wallet.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.util.UUID;

import static com.dwallet.common.exception.ErrorType.REJECTED;
import static java.lang.String.format;

public final class WalletNotFoundException extends BusinessException {

    public static final String MESSAGE = "User %s does not have a wallet yet";

    public WalletNotFoundException(UUID ownerId) {
        super(REJECTED, "WALLET_NOT_FOUND", format(MESSAGE, ownerId));
    }

}
