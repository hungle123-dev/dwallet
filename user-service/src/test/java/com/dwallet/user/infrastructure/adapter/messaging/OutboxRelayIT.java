package com.dwallet.user.infrastructure.adapter.messaging;

import com.dwallet.common.event.outbox.OutboxRelay;
import com.dwallet.user.AbstractIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxRelayIT extends AbstractIT {

    @Autowired
    private UserEventPublisher publisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    @SuppressWarnings("unchecked")
    void shouldKeepEventsInOrderWhenKafkaIsDown() {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(kafka.send(anyString(), eq(first.toString()), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("Kafka is down")));

        //event chưa commit nên bộ gửi đang chạy nền không thấy được
        transactionTemplate.executeWithoutResult(status -> {
            //giữ khóa trước để bộ gửi chạy nền không chen vào
            jdbcTemplate.execute("SELECT pg_advisory_xact_lock(hashtext('outbox'))");
            publisher.userRegistered(first);
            publisher.userRegistered(second);

            new OutboxRelay(jdbcClient, kafka).publish();

            //the second event waits for the first one
            verify(kafka, never()).send(anyString(), eq(second.toString()), anyString());
            assertEquals(2, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM outbox WHERE aggregate_id IN (?, ?) AND published_at IS NULL",
                    Integer.class, first, second));
            status.setRollbackOnly();
        });
    }

}
