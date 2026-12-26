package com.dwallet.transaction.application.port;

import com.dwallet.transaction.application.domain.model.Transaction;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepositoryPort {

    Optional<Transaction> findByIdempotencyKey(UUID userId, String idempotencyKey);

    /**
     * @return trống nếu user đã dùng Idempotency-Key này, kể cả bởi request đang chạy cùng lúc
     */
    Optional<Transaction> create(Transaction transaction);

    /**
     * Khóa dòng giao dịch cho tới khi transaction của database kết thúc.
     */
    Optional<Transaction> lock(UUID id);

    //lưu trạng thái mới và thêm một dòng lịch sử
    void update(Transaction transaction);

}
