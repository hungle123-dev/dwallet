package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class FaceCheckRequiredException extends BusinessException {

    public static final String MESSAGE = "This amount needs a face check";

    public FaceCheckRequiredException() {
        super(REJECTED, "FACE_CHECK_REQUIRED", MESSAGE);
    }

}
