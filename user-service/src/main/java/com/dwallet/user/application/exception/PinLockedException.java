package com.dwallet.user.application.exception;

import com.dwallet.common.exception.BusinessException;

import java.time.Instant;
import java.util.Map;

import static com.dwallet.common.exception.ErrorType.LOCKED;

public final class PinLockedException extends BusinessException {

    public static final String MESSAGE = "PIN is locked after too many wrong attempts";

    public PinLockedException(Instant lockedUntil) {
        super(LOCKED, "PIN_LOCKED", MESSAGE, Map.of("lockedUntil", lockedUntil));
    }

}
