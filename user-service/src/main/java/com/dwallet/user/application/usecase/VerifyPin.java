package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.UserSummary;

import java.util.UUID;

public interface VerifyPin {

    UserSummary verifyPin(UUID userId, String pin);

}
