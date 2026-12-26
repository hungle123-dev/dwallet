package com.dwallet.user.application.usecase;

import com.dwallet.user.application.domain.model.User;

import java.util.UUID;

public interface ReadUser {

    User read(UUID id);

}
