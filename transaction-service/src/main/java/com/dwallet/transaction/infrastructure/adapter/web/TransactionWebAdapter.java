package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.transaction.api.model.TransactionDetailDTO;
import com.dwallet.transaction.api.model.TransactionPageDTO;
import com.dwallet.transaction.application.port.TransactionWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Component
@AllArgsConstructor
public class TransactionWebAdapter {

    private final TransactionWebPort port;

    private final CurrentUser currentUser;

    public TransactionPageDTO list(String type, String status, LocalDate from, LocalDate to,
                                   int limit, String cursor) {
        var userId = currentUser.id();
        var page = port.list(userId, TransactionQueryMapper.toQuery(type, status, from, to, limit, cursor));
        return new TransactionPageDTO()
                .items(page.items().stream().map(item -> TransactionMapper.toDTO(item, userId)).toList())
                .nextCursor(TransactionQueryMapper.encode(page.next()));
    }

    public Optional<TransactionDetailDTO> read(UUID transactionId) {
        var userId = currentUser.id();
        return port.read(userId, transactionId).map(detail -> TransactionMapper.toDTO(detail, userId));
    }

}
