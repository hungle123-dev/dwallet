package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.OnboardingResult;

public interface OnboardUser {

    OnboardingResult onboard(NewUser newUser);

}
