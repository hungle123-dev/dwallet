package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import java.util.Map;
import java.util.UUID;
import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class TransferRejectedException extends BusinessException {

    public static final String MESSAGE = "Transfer was rejected, no money was moved";

    public TransferRejectedException(String code, UUID transactionId) {
        super(REJECTED, code, MESSAGE, Map.of("transactionId", transactionId));
    }

}
