package com.dwallet.transaction.infrastructure.adapter.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface TransactionStatusHistoryRepository extends JpaRepository<TransactionStatusHistoryEntity, UUID> {

    //id là UUIDv7 nên phân được thứ tự khi hai dòng cùng thời điểm
    List<TransactionStatusHistoryEntity> findByTransactionIdOrderByCreatedAtAscIdAsc(UUID transactionId);

}
