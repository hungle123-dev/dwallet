package com.dwallet.user.infrastructure.adapter.persistence;

import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.ProfileUpdate;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.exception.EmailTakenException;
import com.dwallet.user.application.exception.PhoneNumberTakenException;
import com.dwallet.user.application.port.UserRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@AllArgsConstructor
public class UserRepositoryAdapter implements UserRepositoryPort {

    private final UserRepository repository;

    @Override
    public Optional<User> read(UUID id) {
        return repository.findById(id).map(this::toDomainObject);
    }

    @Override
    public Optional<User> readByPhoneNumber(String phoneNumber) {
        return repository.findByPhoneNumber(phoneNumber).map(this::toDomainObject);
    }

    @Override
    public boolean createIfAbsent(NewUser user) {
        if (repository.insertIfAbsent(user.id(), user.email(), user.phoneNumber(), user.fullName()) == 1) {
            return true;
        }
        if (repository.existsById(user.id())) {
            return false;
        }
        if (repository.existsByPhoneNumber(user.phoneNumber())) {
            throw new PhoneNumberTakenException();
        }
        throw new EmailTakenException();
    }

    @Override
    public void update(ProfileUpdate update) {
        repository.updateProfile(update.userId(), update.fullName(), update.dateOfBirth());
    }

    @Override
    public Optional<User> lock(UUID id) {
        return repository.lock(id).map(this::toDomainObject);
    }

    @Override
    public void changeKycStatus(UUID id, KycStatus status) {
        repository.updateKyc(id, status.name(), null);
    }

    @Override
    public void verify(UUID id, String fullName) {
        repository.updateKyc(id, KycStatus.VERIFIED.name(), fullName);
    }

    private User toDomainObject(UserEntity entity) {
        return User.builder()
                .id(entity.getId())
                .email(entity.getEmail())
                .phoneNumber(entity.getPhoneNumber())
                .fullName(entity.getFullName())
                .dateOfBirth(entity.getDateOfBirth())
                .kycStatus(entity.getKycStatus())
                .build();
    }

}
