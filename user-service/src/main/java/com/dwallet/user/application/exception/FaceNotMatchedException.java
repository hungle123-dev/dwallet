package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import static com.dwallet.common.exception.ErrorType.REJECTED;

public final class FaceNotMatchedException extends BusinessException {

    public static final String MESSAGE = "Face does not match the verified one";

    public FaceNotMatchedException() {
        super(REJECTED, "FACE_NOT_MATCHED", MESSAGE);
    }

}
