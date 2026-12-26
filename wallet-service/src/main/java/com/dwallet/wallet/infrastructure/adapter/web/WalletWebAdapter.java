package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.wallet.api.model.StatementDTO;
import com.dwallet.wallet.api.model.StatementLineDTO;
import com.dwallet.wallet.api.model.WalletDTO;
import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.domain.model.Statement;
import com.dwallet.wallet.application.domain.model.StatementLine;
import com.dwallet.wallet.application.port.WalletWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

import static java.time.ZoneOffset.UTC;

@Component
@AllArgsConstructor
public class WalletWebAdapter {

    private final WalletWebPort port;

    private final CurrentUser currentUser;

    public Optional<WalletDTO> getMyWallet() {
        return port.read(currentUser.id()).map(this::toDTO);
    }

    public Optional<StatementDTO> getMyStatement(LocalDate from, LocalDate to, int limit, String cursor) {
        var query = StatementQueryMapper.toQuery(from, to, limit, cursor);
        return port.readStatement(currentUser.id(), query).map(this::toDTO);
    }

    private StatementDTO toDTO(Statement statement) {
        return new StatementDTO()
                .items(statement.lines().stream().map(this::toDTO).toList())
                .nextCursor(StatementQueryMapper.encode(statement.nextSeq()));
    }

    private StatementLineDTO toDTO(StatementLine line) {
        return new StatementLineDTO()
                .entryId(line.getEntryId())
                .transactionReferenceId(line.getReferenceId())
                .postingType(line.getPostingType().name())
                .direction(line.getDirection().name())
                .amount(MoneyMapper.toDTO(line.getAmount(), line.getCurrency()))
                .balanceAfter(MoneyMapper.toDTO(line.getBalanceAfter(), line.getCurrency()))
                .description(line.getDescription())
                .createdAt(line.getCreatedAt().atOffset(UTC));
    }

    private WalletDTO toDTO(Account account) {
        return new WalletDTO()
                .id(account.getId())
                .status(account.getStatus().name())
                .balance(MoneyMapper.toDTO(account.getBalance(), account.getCurrency()));
    }

}
