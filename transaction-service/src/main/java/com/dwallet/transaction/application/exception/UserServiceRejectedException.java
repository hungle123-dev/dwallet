package com.dwallet.transaction.application.exception;

import com.dwallet.common.exception.BusinessException;
import com.dwallet.common.exception.ErrorType;
import java.util.Map;

//user-service từ chối (sai PIN, PIN bị khóa...): trả nguyên mã lỗi cho người dùng
public final class UserServiceRejectedException extends BusinessException {

    public UserServiceRejectedException(ErrorType type, String code, String message, Map<String, Object> properties) {
        super(type, code, message, properties);
    }

}
