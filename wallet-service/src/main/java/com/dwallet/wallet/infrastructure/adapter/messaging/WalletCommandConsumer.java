package com.dwallet.wallet.infrastructure.adapter.messaging;

import com.dwallet.common.event.EventEnvelope;
import com.dwallet.common.event.inbox.EventReader;
import com.dwallet.common.event.inbox.Inbox;
import com.dwallet.common.event.inbox.InvalidEventException;
import com.dwallet.common.exception.BusinessException;
import com.dwallet.wallet.application.domain.model.Currency;
import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.PostingType;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Withdrawal;
import com.dwallet.wallet.application.exception.WalletNotFoundException;
import com.dwallet.wallet.application.usecase.PostToLedger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Component
public class WalletCommandConsumer {

    public static final String TOPIC = "wallet.commands.v1";

    private static final String CONSUMER = "wallet-service";

    private final EventReader eventReader;

    private final ObjectReader payloadReader;

    private final Inbox inbox;

    private final PostToLedger ledger;

    private final WalletEventPublisher publisher;

    private final TransactionTemplate transaction;

    public WalletCommandConsumer(EventReader eventReader, JsonMapper jsonMapper, Inbox inbox, PostToLedger ledger,
                                 WalletEventPublisher publisher, TransactionTemplate transaction) {
        this.eventReader = eventReader;
        this.payloadReader = jsonMapper.readerFor(CommandPayload.class)
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.inbox = inbox;
        this.ledger = ledger;
        this.publisher = publisher;
        this.transaction = transaction;
    }

    //không có @Transactional: lệnh bị từ chối thì transaction ghi sổ phải rollback, câu trả lời nằm ở transaction khác
    @KafkaListener(topics = TOPIC)
    public void consume(String message) {
        var event = eventReader.read(message);
        switch (event.eventType()) {
            case "CreditWallet" -> {
                var command = read(event);
                post(event, command, PostingType.TOPUP_CREDIT, () -> ledger.topup(toTopup(command)));
            }
            case "SettleWithdrawal" -> {
                var command = read(event);
                post(event, command, PostingType.WITHDRAW_SETTLE,
                        () -> ledger.settleWithdrawal(toWithdrawal(command)));
            }
            case "ReleaseFunds" -> {
                var command = read(event);
                post(event, command, PostingType.WITHDRAW_RELEASE,
                        () -> ledger.releaseWithdrawal(toWithdrawal(command)));
            }
            //bỏ qua thì bên gửi chờ mãi mà không ai biết
            default -> throw new InvalidEventException("Unknown wallet command");
        }
    }

    private void post(EventEnvelope<JsonNode> event, CommandPayload command, PostingType type,
                      Supplier<PostingResult> posting) {
        try {
            //lệnh đã ghi từ trước vẫn được trả lời, để bên gửi bị mất câu trả lời thì gửi lại là có
            replyOnce(event, () -> publisher.completed(posting.get().transaction()));
        } catch (BusinessException e) {
            if (type == PostingType.TOPUP_CREDIT && e instanceof WalletNotFoundException) {
                //tiền đã thu, ví có thể đang được mở: thử lại rồi vào DLT, không từ chối
                throw e;
            }
            log.warn("Rejected {} of {}: {}", type, command.referenceId(), e.getCode());
            replyOnce(event, () -> publisher.rejected(command.referenceId(), type, e.getCode()));
        }
    }

    private void replyOnce(EventEnvelope<JsonNode> event, Runnable reply) {
        transaction.executeWithoutResult(status -> {
            if (inbox.markProcessed(event.eventId(), CONSUMER)) {
                reply.run();
            }
        });
    }

    private CommandPayload read(EventEnvelope<JsonNode> event) {
        CommandPayload command;
        try {
            command = payloadReader.readValue(event.payload());
        } catch (JacksonException e) {
            throw new InvalidEventException("Command payload has a wrong type", e);
        }
        if (command == null || command.referenceId() == null || command.ownerId() == null
                || command.amount() == null || command.currency() == null) {
            throw new InvalidEventException("Command is missing referenceId, ownerId, amount or currency");
        }
        return command;
    }

    private Topup toTopup(CommandPayload command) {
        return new Topup(command.referenceId(), command.ownerId(), command.amount(), null);
    }

    private Withdrawal toWithdrawal(CommandPayload command) {
        if (command.fee() == null) {
            throw new InvalidEventException("Command is missing fee");
        }
        return new Withdrawal(command.referenceId(), command.ownerId(), command.amount(), command.fee(), null);
    }

    private record CommandPayload(UUID referenceId, UUID ownerId, Long amount, Long fee, Currency currency) {
    }

}
