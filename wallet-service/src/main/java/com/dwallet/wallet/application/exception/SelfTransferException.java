package com.dwallet.wallet.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class SelfTransferException extends BusinessException {

    public static final String MESSAGE = "Sender and receiver must be different users";

    public SelfTransferException() {
        super(REJECTED, "SELF_TRANSFER_NOT_ALLOWED", MESSAGE);
    }

}
