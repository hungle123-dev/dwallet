package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.LimitPolicy;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.exception.LimitExceededException;
import com.dwallet.transaction.application.port.LimitUsagePort;
import com.dwallet.transaction.application.port.TransactionEventPort;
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

    private final LimitUsagePort limitPort;

    private final TransactionEventPort eventPort;

    private final LimitPolicy limits;

    private final Clock clock;

    /**
     * Tạo giao dịch và trừ hạn mức trong cùng một transaction: vượt hạn mức thì không có giao dịch
     * nào và hạn mức giữ nguyên.
     */
    @Transactional
    public Optional<Transaction> start(Transaction transaction) {
        if (transaction.getAmount() > limits.perTransaction()) {
            throw new LimitExceededException(LimitExceededException.PER_TRANSACTION);
        }
        //tạo trước: request trùng thì không trừ hạn mức lần hai
        var created = port.create(transaction);
        if (created.isPresent()) {
            reserveLimits(transaction);
        }
        return created;
    }

    private void reserveLimits(Transaction transaction) {
        var userId = transaction.getUserId();
        var date = transaction.limitDate();
        var amount = transaction.getAmount();
        if (!limitPort.reserveDay(userId, date, amount, limits.daily())) {
            throw new LimitExceededException(LimitExceededException.DAILY);
        }
        if (!limitPort.reserveMonth(userId, date, amount, limits.monthly())) {
            throw new LimitExceededException(LimitExceededException.MONTHLY);
        }
    }

    @Transactional
    public Transaction complete(UUID id) {
        return finish(id, transaction -> {
            transaction.complete(clock.instant());
            eventPort.completed(transaction);
        });
    }

    @Transactional
    public Transaction fail(UUID id, String code) {
        return finish(id, transaction -> {
            transaction.fail(code);
            limitPort.release(transaction.getUserId(), transaction.limitDate(), transaction.getAmount());
            eventPort.failed(transaction);
        });
    }

    @Transactional
    public void postpone(UUID id) {
        port.touch(id);
    }

    //giao dịch đã kết thúc bởi request hay job khác thì giữ nguyên, nên mỗi giao dịch chỉ có một event
    private Transaction finish(UUID id, Consumer<Transaction> change) {
        var transaction = port.lock(id).orElseThrow();
        if (transaction.getStatus() == TransactionStatus.PROCESSING) {
            change.accept(transaction);
            port.update(transaction);
        }
        return transaction;
    }

}
