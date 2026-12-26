package com.dwallet.wallet.application.usecase;

import com.dwallet.wallet.application.domain.model.Account;

import java.util.Optional;
import java.util.UUID;

public interface ReadWallet {

    Optional<Account> read(UUID ownerId);

}
