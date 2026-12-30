package com.dwallet.user.application.domain.model;

import java.time.Instant;

/**
 * Bằng chứng vừa xác thực khuôn mặt, dùng được một lần.
 */
public record FaceCheck(String token, Instant expiresAt) {

    //không in mã
    @Override
    public String toString() {
        return "Face check until " + expiresAt;
    }

}
