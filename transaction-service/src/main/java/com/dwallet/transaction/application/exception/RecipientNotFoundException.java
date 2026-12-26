package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class RecipientNotFoundException extends BusinessException {

    public static final String MESSAGE = "No user has this phone number";

    public RecipientNotFoundException() {
        super(REJECTED, "RECIPIENT_NOT_FOUND", MESSAGE);
    }

}
