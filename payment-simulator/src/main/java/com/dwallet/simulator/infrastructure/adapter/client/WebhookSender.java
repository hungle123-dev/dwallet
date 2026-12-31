package com.dwallet.simulator.infrastructure.adapter.client;

import com.dwallet.simulator.application.domain.model.Payment;
import com.dwallet.simulator.application.domain.model.SimulatorSettings;
import com.dwallet.simulator.application.port.WebhookPort;
import com.dwallet.simulator.config.SimulatorProperties;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;

@Slf4j
@Component
@AllArgsConstructor
public class WebhookSender implements WebhookPort {

    //chờ 1, 2, 4... giây giữa các lần, tổng cộng khoảng 8 phút
    private static final int MAX_ATTEMPTS = 14;

    private static final Duration MAX_PAUSE = Duration.ofMinutes(1);

    private final RestClient webhookRestClient;

    private final TaskScheduler scheduler;

    private final JsonMapper jsonMapper;

    private final SimulatorProperties properties;

    private final SimulatorSettings settings;

    private final Clock clock;

    @Override
    public void announce(Payment payment) {
        var event = WebhookEvent.of(payment);
        var copies = settings.duplicateWebhook() ? 2 : 1;
        for (int copy = 0; copy < copies; copy++) {
            schedule(event, 1, settings.webhookDelay());
        }
    }

    private void schedule(WebhookEvent event, int attempt, Duration delay) {
        scheduler.schedule(() -> deliver(event, attempt), clock.instant().plus(delay));
    }

    private void deliver(WebhookEvent event, int attempt) {
        if (isAccepted(event)) {
            log.info("Webhook {} delivered, attempt {}", event.eventId(), attempt);
        } else if (attempt == MAX_ATTEMPTS) {
            log.error("Webhook {} given up after {} attempts", event.eventId(), attempt);
        } else {
            schedule(event, attempt + 1, pauseAfter(attempt));
        }
    }

    //ký lại mỗi lần gửi, vì bên nhận từ chối chữ ký quá 5 phút
    private boolean isAccepted(WebhookEvent event) {
        var body = jsonMapper.writeValueAsString(event);
        try {
            var status = webhookRestClient.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Signature", WebhookSignature.sign(body, clock.instant(), properties.webhookSecret()))
                    .body(body)
                    .exchange((request, response) -> response.getStatusCode().value());
            if (status != 200) {
                log.warn("Webhook {} was answered with {}", event.eventId(), status);
            }
            return status == 200;
        } catch (RestClientException e) {
            log.warn("Webhook {} was not delivered: {}", event.eventId(), e.getMessage());
            return false;
        }
    }

    private Duration pauseAfter(int attempt) {
        var pause = Duration.ofSeconds(1L << (attempt - 1));
        return pause.compareTo(MAX_PAUSE) > 0 ? MAX_PAUSE : pause;
    }

}
