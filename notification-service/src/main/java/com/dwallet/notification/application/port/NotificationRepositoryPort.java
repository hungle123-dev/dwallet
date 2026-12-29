package com.dwallet.notification.application.port;

import com.dwallet.notification.application.domain.model.Notification;

import java.time.Instant;
import java.util.UUID;

public interface NotificationRepositoryPort {

    /**
     * Ghi nhận một lần thử gửi.
     *
     * @return {@code false} nếu email này đã được gửi rồi
     */
    boolean startAttempt(Notification notification);

    void markSent(Notification notification, Instant sentAt);

    //những email chưa gửi được của event này
    void markFailed(UUID eventId);

    void deleteCreatedBefore(Instant time);

}
