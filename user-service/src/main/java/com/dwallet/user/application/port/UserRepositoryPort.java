package com.dwallet.user.application.port;

import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepositoryPort {

    Optional<User> read(UUID id);

    /**
     * @return {@code false} nếu user này đã có hồ sơ
     */
    boolean createIfAbsent(NewUser newUser);

}
