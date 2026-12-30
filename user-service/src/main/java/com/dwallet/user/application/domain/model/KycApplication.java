package com.dwallet.user.application.domain.model;

import java.util.UUID;

/**
 * Hồ sơ KYC người dùng gửi lên.
 *
 * @param faceSample chuỗi thay cho dữ liệu khuôn mặt, vì KYC là giả lập
 */
public record KycApplication(UUID userId, String fullName, String idNumber, String faceSample) {

    //không in số CCCD và dữ liệu khuôn mặt
    @Override
    public String toString() {
        return "KYC application of user " + userId;
    }

}
