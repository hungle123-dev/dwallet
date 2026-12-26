package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class SelfTransferException extends BusinessException {

    public static final String MESSAGE = "You cannot send money to yourself";

    public SelfTransferException() {
        super(REJECTED, "SELF_TRANSFER_NOT_ALLOWED", MESSAGE);
    }

}
