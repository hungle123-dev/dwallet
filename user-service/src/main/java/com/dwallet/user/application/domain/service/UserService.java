package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.OnboardingResult;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.exception.NotOnboardedException;
import com.dwallet.user.application.port.UserRepositoryPort;
import com.dwallet.user.application.port.UserWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@AllArgsConstructor
public class UserService implements UserWebPort {

    private final UserRepositoryPort port;

    @Override
    public User read(UUID id) {
        return port.read(id).orElseThrow(NotOnboardedException::new);
    }

    @Override
    @Transactional
    public OnboardingResult onboard(NewUser newUser) {
        var created = port.createIfAbsent(newUser);
        return new OnboardingResult(read(newUser.id()), created);
    }

}
