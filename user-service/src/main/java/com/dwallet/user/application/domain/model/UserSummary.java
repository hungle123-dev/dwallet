package com.dwallet.user.application.domain.model;

import java.util.UUID;

//phần thông tin service khác được biết về một user
public record UserSummary(UUID id, String maskedName, String email, KycStatus kycStatus) {

    public static UserSummary of(User user) {
        return new UserSummary(user.getId(), MaskedName.of(user.getFullName()), user.getEmail(), user.getKycStatus());
    }

}
