package com.dwallet.user.application.domain.model;

import java.util.UUID;

/**
 * Hồ sơ KYC người dùng gửi lên.
 */
public record KycApplication(UUID userId, String fullName, String idNumber) {

    //không in số CCCD
    @Override
    public String toString() {
        return "KYC application of user " + userId;
    }

}
