package com.dwallet.user.application.domain.model;

import com.dwallet.user.application.exception.IncompleteAccountException;

import java.util.UUID;

/**
 * Thông tin lấy từ tài khoản Keycloak để tạo hồ sơ.
 */
public record NewUser(UUID id, String email, String phoneNumber, String fullName) {

    public NewUser {
        if (email == null || phoneNumber == null) {
            throw new IncompleteAccountException();
        }
    }

}
