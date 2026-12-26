package com.dwallet.wallet.infrastructure.adapter.persistence;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.AccountType;
import com.dwallet.wallet.application.port.AccountRepositoryPort;
import lombok.AllArgsConstructor;
import org.hibernate.id.uuid.UuidVersion7Strategy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
@AllArgsConstructor
public class AccountRepositoryAdapter implements AccountRepositoryPort {

    private final AccountRepository repository;

    @Override
    public Optional<Account> readWallet(UUID ownerId) {
        return repository.findByOwnerId(ownerId).map(this::toDomainObject);
    }

    @Override
    public void createWalletIfAbsent(UUID ownerId) {
        repository.insertWalletIfAbsent(UuidVersion7Strategy.INSTANCE.generateUuid(null), ownerId);
    }

    @Override
    public List<Account> lock(Set<UUID> ownerIds, Set<AccountType> systemAccounts) {
        return repository.lock(ownerIds, systemAccounts).stream().map(this::toDomainObject).toList();
    }

    @Override
    public void update(Account account) {
        var entity = repository.findById(account.getId()).orElseThrow();
        entity.setBalance(account.getBalance());
        entity.setLastSeq(account.getLastSeq());
        repository.save(entity);
    }

    private Account toDomainObject(AccountEntity entity) {
        return Account.builder()
                .id(entity.getId())
                .ownerId(entity.getOwnerId())
                .type(entity.getType())
                .currency(entity.getCurrency())
                .status(entity.getStatus())
                .balance(entity.getBalance())
                .lastSeq(entity.getLastSeq())
                .build();
    }

}
