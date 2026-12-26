package com.dwallet.transaction.application.domain.service;

import com.dwallet.transaction.application.domain.model.TransactionDetail;
import com.dwallet.transaction.application.domain.model.TransactionPage;
import com.dwallet.transaction.application.domain.model.TransactionPosition;
import com.dwallet.transaction.application.domain.model.TransactionQuery;
import com.dwallet.transaction.application.port.TransactionRepositoryPort;
import com.dwallet.transaction.application.port.TransactionWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
@AllArgsConstructor
public class TransactionService implements TransactionWebPort {

    private final TransactionRepositoryPort port;

    @Override
    public TransactionPage list(UUID userId, TransactionQuery query) {
        //đọc dư một dòng để biết còn trang sau hay không
        var items = port.findVisibleTo(userId, new TransactionQuery(query.types(), query.statuses(),
                query.from(), query.to(), query.before(), query.limit() + 1));
        if (items.size() <= query.limit()) {
            return new TransactionPage(items, null);
        }
        var page = items.subList(0, query.limit());
        var last = page.getLast();
        return new TransactionPage(page, new TransactionPosition(last.getCreatedAt(), last.getId()));
    }

    @Override
    public Optional<TransactionDetail> read(UUID userId, UUID transactionId) {
        return port.read(transactionId)
                .filter(transaction -> transaction.isVisibleTo(userId))
                .map(transaction -> new TransactionDetail(transaction, port.readHistory(transactionId)));
    }

}
