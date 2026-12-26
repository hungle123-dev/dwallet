package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.Statement;
import com.dwallet.wallet.application.domain.model.StatementQuery;
import com.dwallet.wallet.application.port.AccountRepositoryPort;
import com.dwallet.wallet.application.port.LedgerRepositoryPort;
import com.dwallet.wallet.application.port.WalletWebPort;
import com.dwallet.wallet.application.usecase.OpenWallet;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@AllArgsConstructor
public class WalletService implements WalletWebPort, OpenWallet {

    private final AccountRepositoryPort port;

    private final LedgerRepositoryPort ledgerPort;

    @Override
    public Optional<Account> read(UUID ownerId) {
        return port.readWallet(ownerId);
    }

    @Override
    public Optional<Statement> readStatement(UUID ownerId, StatementQuery query) {
        return port.readWallet(ownerId).map(wallet -> toPage(wallet, query));
    }

    private Statement toPage(Account wallet, StatementQuery query) {
        //đọc dư một dòng để biết còn trang sau hay không
        var lines = ledgerPort.readLines(wallet.getId(),
                new StatementQuery(query.from(), query.to(), query.beforeSeq(), query.limit() + 1));
        if (lines.size() <= query.limit()) {
            return new Statement(lines, null);
        }
        var page = lines.subList(0, query.limit());
        return new Statement(page, page.getLast().getAccountSeq());
    }

    @Override
    @Transactional
    public Account open(UUID ownerId) {
        port.createWalletIfAbsent(ownerId);
        return port.readWallet(ownerId).orElseThrow();
    }

}
