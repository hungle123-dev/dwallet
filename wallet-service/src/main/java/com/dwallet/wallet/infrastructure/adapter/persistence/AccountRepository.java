package com.dwallet.wallet.infrastructure.adapter.persistence;

import com.dwallet.wallet.application.domain.model.AccountType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public interface AccountRepository extends JpaRepository<AccountEntity, UUID> {

    Optional<AccountEntity> findByOwnerId(UUID ownerId);

    //luôn khóa theo thứ tự id, để A chuyển B và B chuyển A cùng lúc không khóa chéo nhau
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from AccountEntity a
            where a.ownerId in :ownerIds or (a.ownerId is null and a.type in :systemAccounts)
            order by a.id
            """)
    List<AccountEntity> lock(Set<UUID> ownerIds, Set<AccountType> systemAccounts);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO accounts (id, owner_id, account_type, currency, status)
            VALUES (:id, :ownerId, 'USER_WALLET', 'VND', 'ACTIVE')
            ON CONFLICT (owner_id, currency) WHERE owner_id IS NOT NULL DO NOTHING
            """)
    void insertWalletIfAbsent(UUID id, UUID ownerId);

}
