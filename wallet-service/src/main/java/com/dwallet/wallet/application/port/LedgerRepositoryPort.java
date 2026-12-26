package com.dwallet.wallet.application.port;

import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.PostingType;
import com.dwallet.wallet.application.domain.model.StatementLine;
import com.dwallet.wallet.application.domain.model.StatementQuery;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerRepositoryPort {

    Optional<LedgerTransaction> read(UUID referenceId, PostingType postingType);

    //mới nhất trước
    List<StatementLine> readLines(UUID accountId, StatementQuery query);

    LedgerTransaction create(LedgerTransaction transaction);

}
