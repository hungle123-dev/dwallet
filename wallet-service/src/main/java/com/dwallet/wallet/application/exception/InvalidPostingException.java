package com.dwallet.wallet.application.exception;

public final class InvalidPostingException extends WalletException {

    public InvalidPostingException(String message) {
        super("VALIDATION_ERROR", message);
    }

}
