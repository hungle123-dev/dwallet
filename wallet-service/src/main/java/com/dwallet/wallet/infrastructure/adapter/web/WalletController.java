package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.api.WalletsApi;
import com.dwallet.wallet.api.model.StatementDTO;
import com.dwallet.wallet.api.model.WalletDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@AllArgsConstructor
public class WalletController implements WalletsApi {

    private final WalletWebAdapter adapter;

    @Override
    public ResponseEntity<WalletDTO> getMyWallet() {
        return adapter.getMyWallet()
                .map(ResponseEntity::ok)
                .orElseThrow(this::walletNotFound);
    }

    @Override
    public ResponseEntity<StatementDTO> getMyStatement(LocalDate from, LocalDate to, Integer limit, String cursor) {
        return adapter.getMyStatement(from, to, limit, cursor)
                .map(ResponseEntity::ok)
                .orElseThrow(this::walletNotFound);
    }

    private ResponseStatusException walletNotFound() {
        return new ResponseStatusException(NOT_FOUND, "Wallet has not been created yet");
    }

}
