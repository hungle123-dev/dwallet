package com.dwallet.notification.application.usecase;

import java.time.Instant;
import java.util.UUID;

public interface NotifyKyc {

    void kycVerified(UUID eventId, String email, Instant reviewedAt);

    void kycRejected(UUID eventId, String email, Instant reviewedAt, String reason);

}
