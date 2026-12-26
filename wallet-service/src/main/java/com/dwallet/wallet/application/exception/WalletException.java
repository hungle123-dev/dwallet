package com.dwallet.wallet.application.exception;

import lombok.Getter;

@Getter
public abstract class WalletException extends RuntimeException {

    private final String code;

    protected WalletException(String code, String message) {
        super(message);
        this.code = code;
    }

}
