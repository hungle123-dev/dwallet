package com.dwallet.common.event.outbox;

import com.dwallet.common.event.EventEnvelope;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.UUID;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Component
public class Outbox {

    private final JdbcClient jdbcClient;

    private final JsonMapper jsonMapper;

    private final Clock clock;

    private final String producer;

    public Outbox(JdbcClient jdbcClient, JsonMapper jsonMapper, Clock clock,
                  @Value("${spring.application.name}") String producer) {
        this.jdbcClient = jdbcClient;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
        this.producer = producer;
    }

    //bắt buộc nằm trong transaction của dữ liệu nghiệp vụ: rollback thì event cũng mất theo
    @Transactional(propagation = MANDATORY)
    public void add(String topic, String aggregateType, UUID aggregateId, String eventType, Object payload) {
        var eventId = UUID.randomUUID();
        var envelope = new EventEnvelope<>(eventId, eventType, 1, clock.instant(), producer,
                aggregateType, aggregateId, aggregateId, null, payload);
        jdbcClient.sql("""
                        INSERT INTO outbox (id, aggregate_type, aggregate_id, topic, event_type, payload)
                        VALUES (:id, :aggregateType, :aggregateId, :topic, :eventType, CAST(:payload AS jsonb))
                        """)
                .param("id", eventId)
                .param("aggregateType", aggregateType)
                .param("aggregateId", aggregateId)
                .param("topic", topic)
                .param("eventType", eventType)
                .param("payload", jsonMapper.writeValueAsString(envelope))
                .update();
    }

}
