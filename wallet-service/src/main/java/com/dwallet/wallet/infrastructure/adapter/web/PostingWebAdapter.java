package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.api.model.EntryDTO;
import com.dwallet.wallet.api.model.PostingDTO;
import com.dwallet.wallet.api.model.PostingRequestDTO;
import com.dwallet.wallet.application.domain.model.Currency;
import com.dwallet.wallet.application.domain.model.LedgerEntry;
import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.exception.InvalidPostingException;
import com.dwallet.wallet.application.port.PostingWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import static java.time.ZoneOffset.UTC;

@Component
@AllArgsConstructor
public class PostingWebAdapter {

    private final PostingWebPort port;

    public PostingResult post(PostingRequestDTO request) {
        return switch (request.getPostingType()) {
            case TRANSFER -> port.transfer(toTransfer(request));
            case TOPUP_CREDIT -> port.topup(toTopup(request));
        };
    }

    public PostingDTO toDTO(LedgerTransaction transaction) {
        return new PostingDTO()
                .ledgerTransactionId(transaction.getId())
                .referenceId(transaction.getReferenceId())
                .postingType(transaction.getPostingType().name())
                .amount(MoneyMapper.toDTO(transaction.getAmount(), transaction.getCurrency()))
                .createdAt(transaction.getCreatedAt().atOffset(UTC))
                .entries(transaction.getEntries().stream()
                        .map(entry -> toDTO(entry, transaction.getCurrency()))
                        .toList());
    }

    private Transfer toTransfer(PostingRequestDTO request) {
        if (request.getCounterpartyOwnerId() == null) {
            throw new InvalidPostingException("counterpartyOwnerId is required for TRANSFER");
        }
        return new Transfer(
                request.getReferenceId(),
                request.getOwnerId(),
                request.getCounterpartyOwnerId(),
                request.getAmount().getAmount(),
                request.getDescription());
    }

    private Topup toTopup(PostingRequestDTO request) {
        if (request.getCounterpartyOwnerId() != null) {
            throw new InvalidPostingException("counterpartyOwnerId is only allowed for TRANSFER");
        }
        return new Topup(
                request.getReferenceId(),
                request.getOwnerId(),
                request.getAmount().getAmount(),
                request.getDescription());
    }

    private EntryDTO toDTO(LedgerEntry entry, Currency currency) {
        return new EntryDTO()
                .lineNo(entry.getLineNo())
                .accountId(entry.getAccountId())
                .direction(entry.getDirection().name())
                .amount(MoneyMapper.toDTO(entry.getAmount(), currency))
                .balanceAfter(entry.getBalanceAfter());
    }

}
