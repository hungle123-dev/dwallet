package com.dwallet.wallet.infrastructure.adapter.messaging;

import com.dwallet.common.event.outbox.Outbox;
import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.PostingType;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Trả lời các lệnh ghi sổ nhận qua Kafka. Lệnh gọi bằng REST đã có câu trả lời ngay nên không phát event.
 */
@Component
@AllArgsConstructor
public class WalletEventPublisher {

    public static final String TOPIC = "wallet.events.v1";

    private final Outbox outbox;

    public void completed(LedgerTransaction transaction) {
        add(transaction.getReferenceId(), "WalletPostingCompleted", new WalletPostingCompleted(
                transaction.getId(), transaction.getReferenceId(), transaction.getPostingType()));
    }

    public void rejected(UUID referenceId, PostingType postingType, String code) {
        add(referenceId, "WalletPostingRejected", new WalletPostingRejected(referenceId, postingType, code));
    }

    //key là mã lệnh, tức id giao dịch, để bên gửi lệnh nhận câu trả lời theo thứ tự
    private void add(UUID referenceId, String eventType, Object payload) {
        outbox.add(TOPIC, "Transaction", referenceId, eventType, payload);
    }

    private record WalletPostingCompleted(UUID ledgerTransactionId, UUID referenceId, PostingType postingType) {
    }

    private record WalletPostingRejected(UUID referenceId, PostingType postingType, String code) {
    }

}
