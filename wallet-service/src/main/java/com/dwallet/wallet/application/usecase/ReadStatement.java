package com.dwallet.wallet.application.usecase;

import com.dwallet.wallet.application.domain.model.Statement;
import com.dwallet.wallet.application.domain.model.StatementQuery;

import java.util.Optional;
import java.util.UUID;

public interface ReadStatement {

    //trống nếu user chưa có ví
    Optional<Statement> readStatement(UUID ownerId, StatementQuery query);

}
