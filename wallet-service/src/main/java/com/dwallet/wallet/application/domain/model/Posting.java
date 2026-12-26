package com.dwallet.wallet.application.domain.model;

import java.util.UUID;

/**
 * Lệnh ghi sổ: chuyển một số tiền từ tài khoản này sang tài khoản khác.
 */
public interface Posting {

    PostingType type();

    UUID referenceId();

    long amount();

    String description();

}
