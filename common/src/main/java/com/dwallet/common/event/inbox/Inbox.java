package com.dwallet.common.event.inbox;

import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;

@Component
@AllArgsConstructor
public class Inbox {

    private final JdbcClient jdbcClient;

    /**
     * Ghi nhận đã xử lý event, trong cùng transaction với việc xử lý.
     *
     * @return {@code false} nếu event này đã được xử lý rồi
     */
    @Transactional(propagation = MANDATORY)
    public boolean markProcessed(UUID eventId, String consumer) {
        return jdbcClient.sql("""
                        INSERT INTO processed_events (event_id, consumer) VALUES (:eventId, :consumer)
                        ON CONFLICT DO NOTHING
                        """)
                .param("eventId", eventId)
                .param("consumer", consumer)
                .update() == 1;
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void deleteOld() {
        jdbcClient.sql("DELETE FROM processed_events WHERE processed_at < now() - interval '30 days'").update();
    }

}
