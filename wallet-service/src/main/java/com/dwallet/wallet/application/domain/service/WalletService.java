package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.application.domain.model.Account;
import com.dwallet.wallet.application.port.AccountRepositoryPort;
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

    @Override
    public Optional<Account> read(UUID ownerId) {
        return port.readWallet(ownerId);
    }

    @Override
    @Transactional
    public Account open(UUID ownerId) {
        port.createWalletIfAbsent(ownerId);
        return port.readWallet(ownerId).orElseThrow();
    }

}
