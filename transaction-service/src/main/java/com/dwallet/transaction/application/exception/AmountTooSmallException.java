package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class AmountTooSmallException extends BusinessException {

    public static final String MESSAGE = "The smallest amount is 1000 VND";

    public AmountTooSmallException() {
        super(REJECTED, "AMOUNT_TOO_SMALL", MESSAGE);
    }

}
