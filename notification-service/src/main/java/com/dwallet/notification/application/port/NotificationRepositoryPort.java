package com.dwallet.notification.application.port;

import com.dwallet.notification.application.domain.model.Notification;

import java.time.Instant;

public interface NotificationRepositoryPort {

    /**
     * Ghi nhận một lần thử gửi.
     *
     * @return {@code false} nếu email này đã được gửi rồi
     */
    boolean startAttempt(Notification notification);

    void markSent(Notification notification, Instant sentAt);

    void deleteCreatedBefore(Instant time);

}
