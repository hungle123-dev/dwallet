package com.dwallet.wallet.application.usecase;

import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.domain.model.Withdrawal;

public interface PostToLedger {

    PostingResult transfer(Transfer transfer);

    PostingResult topup(Topup topup);

    PostingResult holdWithdrawal(Withdrawal withdrawal);

    //trả tiền đang giữ về ví
    PostingResult releaseWithdrawal(Withdrawal withdrawal);

    //tiền đang giữ đã ra ngân hàng, phí thành doanh thu
    PostingResult settleWithdrawal(Withdrawal withdrawal);

}
