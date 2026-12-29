package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.domain.model.TransactionType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TransactionRepository extends JpaRepository<TransactionEntity, UUID> {

    Optional<TransactionEntity> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TransactionEntity t where t.id = :id")
    Optional<TransactionEntity> lock(UUID id);

    List<TransactionEntity> findByStatusAndUpdatedAtBeforeOrderByUpdatedAt(
            TransactionStatus status, Instant updatedBefore, Limit limit);

    @Modifying
    @Query("""
            update TransactionEntity t set t.idempotencyKey = null
            where t.idempotencyKey is not null and t.createdAt < :createdBefore
                and t.status <> com.dwallet.transaction.application.domain.model.TransactionStatus.PROCESSING
            """)
    void removeIdempotencyKeys(Instant createdBefore);

    @Query("""
            select t from TransactionEntity t
            where (t.userId = :userId or t.counterpartyUserId = :userId
                    and t.status = com.dwallet.transaction.application.domain.model.TransactionStatus.COMPLETED)
                and t.type in :types and t.status in :statuses
                and t.createdAt >= :from and t.createdAt < :to
                and (t.createdAt < :beforeTime or t.createdAt = :beforeTime and t.id < :beforeId)
            order by t.createdAt desc, t.id desc
            """)
    List<TransactionEntity> findVisibleTo(UUID userId, Set<TransactionType> types, Set<TransactionStatus> statuses,
                                          Instant from, Instant to, Instant beforeTime, UUID beforeId, Limit limit);

    @Modifying
    @Query("""
            update TransactionEntity t set t.updatedAt = :now
            where t.id = :id
                and t.status = com.dwallet.transaction.application.domain.model.TransactionStatus.PROCESSING
            """)
    void touch(UUID id, Instant now);

    //không ghi gì nếu Idempotency-Key đã được dùng, kể cả bởi request đang chạy cùng lúc
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO transactions (id, type, status, user_id, counterparty_user_id, sender_name, counterparty_name,
                                      sender_email, counterparty_email,
                                      amount, currency, description, idempotency_key, request_hash,
                                      created_at, updated_at)
            VALUES (:#{#t.id}, :#{#t.type.name()}, :#{#t.status.name()}, :#{#t.userId}, :#{#t.counterpartyUserId},
                    :#{#t.senderName}, :#{#t.counterpartyName},
                    :#{#t.senderEmail}, :#{#t.counterpartyEmail}, :#{#t.amount}, :#{#t.currency.name()},
                    :#{#t.description}, :#{#t.idempotencyKey}, :#{#t.requestHash},
                    :#{#t.createdAt}, :#{#t.updatedAt})
            ON CONFLICT (user_id, idempotency_key) WHERE idempotency_key IS NOT NULL DO NOTHING
            """)
    int insertIfAbsent(TransactionEntity t);

}
