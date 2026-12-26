package com.dwallet.wallet.application.exception;

public final class SelfTransferException extends WalletException {

    public static final String MESSAGE = "Sender and receiver must be different users";

    public SelfTransferException() {
        super("SELF_TRANSFER_NOT_ALLOWED", MESSAGE);
    }

}
