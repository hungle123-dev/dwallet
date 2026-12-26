package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.transaction.api.model.CounterpartyDTO;
import com.dwallet.transaction.api.model.MoneyDTO;
import com.dwallet.transaction.api.model.TransferDTO;
import com.dwallet.transaction.api.model.TransferRequestDTO;
import com.dwallet.transaction.application.domain.model.Currency;
import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.domain.model.TransferCommand;
import com.dwallet.transaction.application.exception.IdempotencyKeyMissingException;
import com.dwallet.transaction.application.exception.TransferRejectedException;
import com.dwallet.transaction.application.port.TransferWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.UUID;
import static java.time.ZoneOffset.UTC;

@Component
@AllArgsConstructor
public class TransferWebAdapter {

    private final TransferWebPort port;

    private final CurrentUser currentUser;

    public TransferDTO transfer(UUID idempotencyKey, TransferRequestDTO request) {
        if (idempotencyKey == null) {
            throw new IdempotencyKeyMissingException();
        }
        var transaction = port.transfer(TransferCommand.builder()
                .userId(currentUser.id())
                .idempotencyKey(idempotencyKey.toString())
                .recipientPhone(request.getRecipientPhone())
                .amount(request.getAmount().getAmount())
                .currency(Currency.valueOf(request.getAmount().getCurrency().getValue()))
                .description(request.getDescription())
                .pin(request.getPin())
                .build());
        //gửi lại một giao dịch đã thất bại cũng nhận đúng lỗi đó
        if (transaction.getStatus() == TransactionStatus.FAILED) {
            throw new TransferRejectedException(transaction.getFailureCode(), transaction.getId());
        }
        return toDTO(transaction);
    }

    private TransferDTO toDTO(Transaction transaction) {
        return new TransferDTO()
                .transactionId(transaction.getId())
                .type(transaction.getType().name())
                .status(transaction.getStatus().name())
                .amount(toMoney(transaction.getAmount(), transaction.getCurrency()))
                .fee(toMoney(0, transaction.getCurrency()))
                .counterparty(new CounterpartyDTO()
                        .userId(transaction.getCounterpartyUserId())
                        .maskedName(transaction.getCounterpartyName()))
                .description(transaction.getDescription())
                .createdAt(transaction.getCreatedAt().atOffset(UTC))
                .completedAt(transaction.getCompletedAt() == null ? null
                        : transaction.getCompletedAt().atOffset(UTC));
    }

    private MoneyDTO toMoney(long amount, Currency currency) {
        return new MoneyDTO()
                .amount(amount)
                .currency(MoneyDTO.CurrencyEnum.fromValue(currency.name()));
    }

}
