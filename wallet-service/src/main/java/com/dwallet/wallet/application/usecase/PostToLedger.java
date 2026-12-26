package com.dwallet.wallet.application.usecase;

import com.dwallet.wallet.application.domain.model.PostingResult;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;

public interface PostToLedger {

    PostingResult transfer(Transfer transfer);

    PostingResult topup(Topup topup);

}
