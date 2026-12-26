package com.dwallet.common.event.outbox;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.concurrent.ExecutionException;

@Slf4j
@Component
@AllArgsConstructor
public class OutboxRelay {

    private final JdbcClient jdbcClient;

    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelay = 500)
    @Transactional
    public void publish() {
        //mỗi lúc chỉ một instance gửi, để event của cùng một đối tượng không bị đảo thứ tự
        var locked = jdbcClient.sql("SELECT pg_try_advisory_xact_lock(hashtext('outbox'))")
                .query(Boolean.class)
                .single();
        if (!locked) {
            return;
        }
        var events = jdbcClient.sql("""
                        SELECT id, topic, aggregate_id, payload::text AS payload FROM outbox
                        WHERE published_at IS NULL ORDER BY seq LIMIT 100
                        """)
                .query(PendingEvent.class)
                .list();
        for (var event : events) {
            if (!send(event)) {
                //dừng ở đây để giữ thứ tự, lần chạy sau gửi tiếp
                return;
            }
            jdbcClient.sql("UPDATE outbox SET published_at = now() WHERE id = :id")
                    .param("id", event.id())
                    .update();
        }
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void deletePublished() {
        jdbcClient.sql("DELETE FROM outbox WHERE published_at < now() - interval '7 days'").update();
    }

    //chỉ trả true khi Kafka đã xác nhận
    private boolean send(PendingEvent event) {
        try {
            kafkaTemplate.send(event.topic(), event.aggregateId().toString(), event.payload()).get();
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | RuntimeException e) {
            log.warn("Could not publish event {}: {}", event.id(), e.getMessage());
        }
        return false;
    }

    private record PendingEvent(UUID id, String topic, UUID aggregateId, String payload) {
    }

}
