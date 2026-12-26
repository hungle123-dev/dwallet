package com.dwallet.wallet.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.util.UUID;

import static com.dwallet.common.exception.ErrorType.REJECTED;
import static java.lang.String.format;

public final class WalletLockedException extends BusinessException {

    public static final String MESSAGE = "Account %s is locked";

    public WalletLockedException(UUID accountId) {
        super(REJECTED, "WALLET_LOCKED", format(MESSAGE, accountId));
    }

}
