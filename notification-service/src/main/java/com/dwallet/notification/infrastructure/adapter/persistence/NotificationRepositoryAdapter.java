package com.dwallet.notification.infrastructure.adapter.persistence;

import com.dwallet.notification.application.domain.model.Notification;
import com.dwallet.notification.application.port.NotificationRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

//vài câu lệnh trên một bảng, không cần entity
@Component
@AllArgsConstructor
public class NotificationRepositoryAdapter implements NotificationRepositoryPort {

    private final JdbcClient jdbcClient;

    @Override
    public boolean startAttempt(Notification notification) {
        return jdbcClient.sql("""
                        INSERT INTO notifications AS n (event_id, recipient, template, status, attempts)
                        VALUES (:eventId, :recipient, :template, 'PENDING', 1)
                        ON CONFLICT (event_id, recipient, template) DO UPDATE
                        SET status = 'PENDING', attempts = n.attempts + 1
                        WHERE n.status <> 'SENT'
                        """)
                .param("eventId", notification.eventId())
                .param("recipient", notification.recipient())
                .param("template", notification.template().name())
                .update() == 1;
    }

    @Override
    public void markSent(Notification notification, Instant sentAt) {
        jdbcClient.sql("""
                        UPDATE notifications SET status = 'SENT', sent_at = :sentAt
                        WHERE event_id = :eventId AND recipient = :recipient AND template = :template
                        """)
                .param("sentAt", Timestamp.from(sentAt))
                .param("eventId", notification.eventId())
                .param("recipient", notification.recipient())
                .param("template", notification.template().name())
                .update();
    }

    @Override
    public void markFailed(UUID eventId) {
        jdbcClient.sql("UPDATE notifications SET status = 'FAILED' WHERE event_id = :eventId AND status = 'PENDING'")
                .param("eventId", eventId)
                .update();
    }

    @Override
    public void deleteCreatedBefore(Instant time) {
        jdbcClient.sql("DELETE FROM notifications WHERE created_at < :time")
                .param("time", Timestamp.from(time))
                .update();
    }

}
