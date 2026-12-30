package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class InvalidFaceCheckException extends BusinessException {

    public static final String MESSAGE = "Face check is expired or was already used";

    public InvalidFaceCheckException() {
        super(REJECTED, "INVALID_FACE_CHECK", MESSAGE);
    }

}
