package com.dwallet.wallet.application.domain.model;

import java.util.UUID;

/**
 * Lệnh ghi sổ: chuyển một số tiền giữa các tài khoản.
 */
public interface Posting {

    UUID referenceId();

    long amount();

    //chỉ rút tiền mới có phí
    default long fee() {
        return 0;
    }

    String description();

}
