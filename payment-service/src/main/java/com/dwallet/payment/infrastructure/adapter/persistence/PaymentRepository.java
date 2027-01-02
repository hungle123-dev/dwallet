package com.dwallet.payment.infrastructure.adapter.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {

    Optional<PaymentEntity> findByTransactionId(UUID transactionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentEntity p where p.id = :id")
    Optional<PaymentEntity> lock(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentEntity p where p.provider = :provider and p.sessionId = :sessionId")
    Optional<PaymentEntity> lockBySessionId(String provider, String sessionId);

    List<PaymentEntity> findByNextCheckAtLessThanEqualOrderByNextCheckAt(Instant now, Limit limit);

    //không ghi gì nếu giao dịch đã có khoản thu, kể cả do request đang chạy cùng lúc
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO payments (id, transaction_id, direction, provider, amount, currency, status,
                                  created_at, updated_at)
            VALUES (:#{#p.id}, :#{#p.transactionId}, :#{#p.direction}, :#{#p.provider}, :#{#p.amount},
                    :#{#p.currency.name()}, :#{#p.status.name()}, :#{#p.createdAt}, :#{#p.updatedAt})
            ON CONFLICT (transaction_id) DO NOTHING
            """)
    void insertIfAbsent(PaymentEntity p);

}
