package com.dwallet.transaction.application.domain.model;

import java.util.UUID;

/**
 * Một bên của giao dịch, theo những gì user-service cho biết.
 */
public record Party(UUID id, String maskedName, String email, String kycStatus) {

    public boolean isVerified() {
        return "VERIFIED".equals(kycStatus);
    }

}
