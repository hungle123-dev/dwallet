package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.ProfileUpdate;
import com.dwallet.user.application.domain.model.User;

public interface UpdateProfile {

    User update(ProfileUpdate update);

}
