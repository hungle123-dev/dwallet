package com.dwallet.transaction.application.usecase;

import com.dwallet.transaction.application.domain.model.Transaction;
import com.dwallet.transaction.application.domain.model.TransferCommand;

public interface TransferMoney {

    /**
     * @return giao dịch ở trạng thái hiện tại; gửi lại cùng Idempotency-Key thì trả giao dịch cũ
     */
    Transaction transfer(TransferCommand command);

}
