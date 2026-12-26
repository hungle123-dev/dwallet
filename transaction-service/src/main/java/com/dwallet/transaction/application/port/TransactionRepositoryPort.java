package com.dwallet.transaction.application.port;

import com.dwallet.transaction.application.domain.model.StatusChange;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionQuery;
import java.time.Instant;
import java.util.List;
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

    Optional<Transaction> read(UUID id);

    //cũ nhất trước
    List<StatusChange> readHistory(UUID transactionId);

    //giao dịch user đã gửi, và giao dịch đã hoàn tất mà user nhận; mới nhất trước
    List<Transaction> findVisibleTo(UUID userId, TransactionQuery query);

    //cũ nhất trước
    List<Transaction> findProcessingBefore(Instant updatedBefore, int limit);

    //chỉ bỏ key của giao dịch đã kết thúc; giao dịch không bị xóa
    void removeIdempotencyKeysBefore(Instant createdBefore);

    //ghi nhận vừa thử giao dịch còn đang xử lý
    void touch(UUID id);

    //lưu trạng thái mới và thêm một dòng lịch sử
    void update(Transaction transaction);

}
