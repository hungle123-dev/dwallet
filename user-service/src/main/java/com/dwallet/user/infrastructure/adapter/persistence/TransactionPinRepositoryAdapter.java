package com.dwallet.user.infrastructure.adapter.persistence;

import com.dwallet.user.application.domain.model.TransactionPin;
import com.dwallet.user.application.port.TransactionPinRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Component
@AllArgsConstructor
public class TransactionPinRepositoryAdapter implements TransactionPinRepositoryPort {

    private final TransactionPinRepository repository;

    private final Clock clock;

    @Override
    public boolean createIfAbsent(UUID userId, String hash) {
        return repository.insertIfAbsent(userId, hash) == 1;
    }

    @Override
    public Optional<TransactionPin> lock(UUID userId) {
        return repository.lock(userId).map(this::toDomainObject);
    }

    @Override
    public void update(TransactionPin pin) {
        repository.save(TransactionPinEntity.builder()
                .userId(pin.getUserId())
                .pinHash(pin.getHash())
                .failedAttempts(pin.getFailedAttempts())
                .lockedUntil(pin.getLockedUntil())
                .updatedAt(clock.instant())
                .build());
    }

    private TransactionPin toDomainObject(TransactionPinEntity entity) {
        return TransactionPin.builder()
                .userId(entity.getUserId())
                .hash(entity.getPinHash())
                .failedAttempts(entity.getFailedAttempts())
                .lockedUntil(entity.getLockedUntil())
                .build();
    }

}
