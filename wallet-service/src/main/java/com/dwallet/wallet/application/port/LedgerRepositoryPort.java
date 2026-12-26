package com.dwallet.wallet.application.port;

import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.PostingType;

import java.util.Optional;
import java.util.UUID;

public interface LedgerRepositoryPort {

    Optional<LedgerTransaction> read(UUID referenceId, PostingType postingType);

    LedgerTransaction create(LedgerTransaction transaction);

}
