package com.dwallet.transaction.application.port;

import com.dwallet.transaction.application.domain.model.PostingOutcome;
import com.dwallet.transaction.application.domain.model.Transaction;

public interface WalletServicePort {

    //false khi wallet-service lỗi liên tục và đang tạm không được gọi tới
    boolean isAvailable();

    //gửi lại cùng giao dịch thì sổ cái không ghi hai lần
    PostingOutcome post(Transaction transaction);

}
