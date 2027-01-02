package com.dwallet.payment.infrastructure.adapter.persistence;

import com.dwallet.payment.application.domain.model.WebhookEvent;
import com.dwallet.payment.application.port.WebhookEventPort;
import lombok.AllArgsConstructor;
import org.hibernate.id.uuid.UuidVersion7Strategy;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

//chỉ có một câu lệnh, không cần entity
@Component
@AllArgsConstructor
public class WebhookEventAdapter implements WebhookEventPort {

    private final JdbcClient jdbcClient;

    //cùng webhook tới hai lần một lúc thì lần sau chờ lần trước xong mới biết mình có trùng không
    @Override
    public boolean saveIfAbsent(WebhookEvent event) {
        return jdbcClient.sql("""
                        INSERT INTO webhook_events (id, provider, provider_event_id, raw_payload)
                        VALUES (:id, :provider, :eventId, CAST(:payload AS jsonb))
                        ON CONFLICT (provider, provider_event_id) DO NOTHING
                        """)
                .param("id", UuidVersion7Strategy.INSTANCE.generateUuid(null))
                .param("provider", PaymentRepositoryAdapter.PROVIDER)
                .param("eventId", event.id())
                .param("payload", event.rawPayload())
                .update() == 1;
    }

}
