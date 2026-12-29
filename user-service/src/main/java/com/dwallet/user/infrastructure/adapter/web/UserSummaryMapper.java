package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.api.model.UserSummaryDTO;
import com.dwallet.user.application.domain.model.UserSummary;

public final class UserSummaryMapper {

    private UserSummaryMapper() {
    }

    public static UserSummaryDTO toDTO(UserSummary user) {
        return new UserSummaryDTO()
                .id(user.id())
                .maskedName(user.maskedName())
                .email(user.email())
                .kycStatus(user.kycStatus().name());
    }

}
