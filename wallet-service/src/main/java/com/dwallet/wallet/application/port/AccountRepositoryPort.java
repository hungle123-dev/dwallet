package com.dwallet.wallet.application.port;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.AccountType;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AccountRepositoryPort {

    Optional<Account> readWallet(UUID ownerId);

    void createWalletIfAbsent(UUID ownerId);

    /**
     * Khóa ví của các user và các tài khoản hệ thống cho tới khi transaction kết thúc.
     */
    List<Account> lock(Set<UUID> ownerIds, Set<AccountType> systemAccounts);

    void update(Account account);

}
