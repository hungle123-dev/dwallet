package com.dwallet.user.infrastructure.adapter.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TransactionPinRepository extends JpaRepository<TransactionPinEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from TransactionPinEntity p where p.userId = :userId")
    Optional<TransactionPinEntity> lock(UUID userId);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO transaction_pins (user_id, pin_hash) VALUES (:userId, :pinHash)
            ON CONFLICT (user_id) DO NOTHING
            """)
    int insertIfAbsent(UUID userId, String pinHash);

}
