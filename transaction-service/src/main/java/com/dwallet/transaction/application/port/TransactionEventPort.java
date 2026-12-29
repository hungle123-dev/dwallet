package com.dwallet.transaction.application.port;

import com.dwallet.transaction.application.domain.model.Transaction;

//gửi đi sau khi transaction hiện tại của database commit
public interface TransactionEventPort {

    void completed(Transaction transaction);

    void failed(Transaction transaction);

}
