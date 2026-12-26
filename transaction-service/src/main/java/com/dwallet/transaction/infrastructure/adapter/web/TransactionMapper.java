package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.transaction.api.model.CounterpartyDTO;
import com.dwallet.transaction.api.model.MoneyDTO;
import com.dwallet.transaction.api.model.StatusChangeDTO;
import com.dwallet.transaction.api.model.TransactionDetailDTO;
import com.dwallet.transaction.api.model.TransactionDTO;
import com.dwallet.transaction.application.domain.model.Currency;
import com.dwallet.transaction.application.domain.model.Direction;
import com.dwallet.transaction.application.domain.model.StatusChange;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionDetail;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static java.time.ZoneOffset.UTC;

//cùng một giao dịch trả khác nhau cho người gửi và người nhận
public final class TransactionMapper {

    private TransactionMapper() {
    }

    public static TransactionDTO toDTO(Transaction transaction, UUID viewerId) {
        var direction = transaction.directionFor(viewerId);
        return new TransactionDTO()
                .transactionId(transaction.getId())
                .type(transaction.getType().name())
                .direction(direction.name())
                .status(transaction.getStatus().name())
                .amount(toMoney(transaction.getAmount(), transaction.getCurrency()))
                .fee(toMoney(0, transaction.getCurrency()))
                .counterparty(counterparty(transaction, direction))
                .description(transaction.getDescription())
                .createdAt(toTime(transaction.getCreatedAt()))
                .completedAt(toTime(transaction.getCompletedAt()));
    }

    public static TransactionDetailDTO toDTO(TransactionDetail detail, UUID viewerId) {
        var summary = toDTO(detail.transaction(), viewerId);
        return new TransactionDetailDTO()
                .transactionId(summary.getTransactionId())
                .type(summary.getType())
                .direction(summary.getDirection())
                .status(summary.getStatus())
                .amount(summary.getAmount())
                .fee(summary.getFee())
                .counterparty(summary.getCounterparty())
                .description(summary.getDescription())
                .createdAt(summary.getCreatedAt())
                .completedAt(summary.getCompletedAt())
                .failureCode(detail.transaction().getFailureCode())
                .history(detail.history().stream().map(TransactionMapper::toDTO).toList());
    }

    private static CounterpartyDTO counterparty(Transaction transaction, Direction direction) {
        return direction == Direction.OUT
                ? new CounterpartyDTO()
                        .userId(transaction.getCounterpartyUserId())
                        .maskedName(transaction.getCounterpartyName())
                : new CounterpartyDTO()
                        .userId(transaction.getUserId())
                        .maskedName(transaction.getSenderName());
    }

    private static StatusChangeDTO toDTO(StatusChange change) {
        return new StatusChangeDTO()
                .status(change.status().name())
                .reason(change.reason())
                .at(toTime(change.at()));
    }

    private static MoneyDTO toMoney(long amount, Currency currency) {
        return new MoneyDTO()
                .amount(amount)
                .currency(MoneyDTO.CurrencyEnum.fromValue(currency.name()));
    }

    private static OffsetDateTime toTime(Instant instant) {
        return instant == null ? null : instant.atOffset(UTC);
    }

}
