package com.dwallet.transaction.application.usecase;

import com.dwallet.transaction.application.domain.model.TransactionDetail;
import com.dwallet.transaction.application.domain.model.TransactionPage;
import com.dwallet.transaction.application.domain.model.TransactionQuery;

import java.util.Optional;
import java.util.UUID;

public interface ReadTransactions {

    //mới nhất trước
    TransactionPage list(UUID userId, TransactionQuery query);

    //trống nếu không có, hoặc không phải giao dịch user được xem
    Optional<TransactionDetail> read(UUID userId, UUID transactionId);

}
