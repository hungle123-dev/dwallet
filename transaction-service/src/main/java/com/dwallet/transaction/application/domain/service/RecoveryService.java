package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.port.RecoveryPort;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import com.dwallet.transaction.application.port.WalletServicePort;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;

@Slf4j
@Service
@AllArgsConstructor
public class RecoveryService implements RecoveryPort {

    //đủ lâu để không còn lời gọi nào của request ban đầu đang chờ
    private static final Duration STUCK_AFTER = Duration.ofMinutes(5);

    private static final Duration KEY_LIFETIME = Duration.ofHours(24);

    private static final int BATCH = 100;

    private final TransactionRepositoryPort repositoryPort;

    private final WalletServicePort walletPort;

    private final TransactionRecorder recorder;

    private final Clock clock;

    //nhiều instance cùng chạy cũng không sao: sổ cái chống ghi trùng, đổi trạng thái có khóa dòng
    @Override
    public void recoverStuck() {
        for (var transaction : repositoryPort.findProcessingBefore(clock.instant().minus(STUCK_AFTER), BATCH)) {
            try {
                recover(transaction);
            } catch (RuntimeException e) {
                log.warn("Could not recover transaction {}", transaction.getId(), e);
            }
        }
    }

    @Override
    @Transactional
    public void forgetOldIdempotencyKeys() {
        repositoryPort.removeIdempotencyKeysBefore(clock.instant().minus(KEY_LIFETIME));
    }

    //gửi lại đúng lệnh ghi sổ: đã ghi rồi thì sổ cái trả kết quả cũ, chưa thì ghi bây giờ
    private void recover(Transaction transaction) {
        var outcome = walletPort.post(transaction);
        switch (outcome.result()) {
            case POSTED -> recorder.complete(transaction.getId());
            case REJECTED -> recorder.fail(transaction.getId(), outcome.code());
            //xếp xuống cuối hàng, để những giao dịch này không chiếm hết mỗi đợt
            case UNKNOWN -> recorder.postpone(transaction.getId());
            case NOT_SENT -> log.info("Ledger is unavailable, transaction {} waits", transaction.getId());
        }
    }

}
