package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.api.WalletsApi;
import com.dwallet.wallet.api.model.WalletDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@AllArgsConstructor
public class WalletController implements WalletsApi {

    private final WalletWebAdapter adapter;

    @Override
    public ResponseEntity<WalletDTO> getMyWallet() {
        return adapter.getMyWallet()
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Wallet has not been created yet"));
    }

}
