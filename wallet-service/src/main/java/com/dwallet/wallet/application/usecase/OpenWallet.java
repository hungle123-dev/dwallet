package com.dwallet.wallet.application.usecase;

import com.dwallet.wallet.application.domain.model.Account;

import java.util.UUID;

public interface OpenWallet {

    Account open(UUID ownerId);

}
