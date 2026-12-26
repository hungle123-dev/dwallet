package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.UserSummary;

import java.util.Optional;

public interface FindUser {

    Optional<UserSummary> findByPhoneNumber(String phoneNumber);

}
