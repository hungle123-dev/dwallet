package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

//giữ ranh giới transaction của database, để không transaction nào mở trong lúc gọi service khác
@Service
@AllArgsConstructor
public class TransactionRecorder {

    private final TransactionRepositoryPort port;

    private final Clock clock;

    @Transactional
    public Optional<Transaction> start(Transaction transaction) {
        return port.create(transaction);
    }

    @Transactional
    public Transaction complete(UUID id) {
        return finish(id, transaction -> transaction.complete(clock.instant()));
    }

    @Transactional
    public Transaction fail(UUID id, String code) {
        return finish(id, transaction -> transaction.fail(code));
    }

    //giao dịch đã kết thúc bởi request hay job khác thì giữ nguyên
    private Transaction finish(UUID id, Consumer<Transaction> change) {
        var transaction = port.lock(id).orElseThrow();
        if (transaction.getStatus() == TransactionStatus.PROCESSING) {
            change.accept(transaction);
            port.update(transaction);
        }
        return transaction;
    }

}
