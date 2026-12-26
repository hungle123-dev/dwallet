package com.dwallet.user.application.port;

import com.dwallet.user.application.usecase.FindUser;
import com.dwallet.user.application.usecase.OnboardUser;
import com.dwallet.user.application.usecase.ReadUser;
import com.dwallet.user.application.usecase.UpdateProfile;

public interface UserWebPort extends ReadUser, OnboardUser, UpdateProfile, FindUser {

}
