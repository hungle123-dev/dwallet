package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.common.security.CurrentUser;
import com.dwallet.wallet.api.model.WalletDTO;
import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.port.WalletWebPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@AllArgsConstructor
public class WalletWebAdapter {

    private final WalletWebPort port;

    private final CurrentUser currentUser;

    public Optional<WalletDTO> getMyWallet() {
        return port.read(currentUser.id()).map(this::toDTO);
    }

    private WalletDTO toDTO(Account account) {
        return new WalletDTO()
                .id(account.getId())
                .status(account.getStatus().name())
                .balance(MoneyMapper.toDTO(account.getBalance(), account.getCurrency()));
    }

}
