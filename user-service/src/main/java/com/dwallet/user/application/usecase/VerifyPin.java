package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.UserSummary;

import java.util.UUID;

public interface VerifyPin {

    /**
     * @param faceCheckToken trống nếu không kèm xác thực khuôn mặt; có thì phải dùng được, và chỉ dùng được một lần
     */
    UserSummary verifyPin(UUID userId, String pin, String faceCheckToken);

}
