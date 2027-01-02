package com.dwallet.payment.infrastructure.adapter.web;

import com.dwallet.payment.application.domain.model.PaymentResult;
import com.dwallet.payment.application.domain.model.WebhookEvent;
import com.dwallet.payment.application.port.WebhookWebPort;
import com.dwallet.payment.config.SimulatorProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Component
public class WebhookWebAdapter {

    private final WebhookWebPort port;

    private final SimulatorProperties properties;

    private final ObjectReader reader;

    private final Clock clock;

    public WebhookWebAdapter(WebhookWebPort port, SimulatorProperties properties, JsonMapper jsonMapper, Clock clock) {
        this.port = port;
        this.properties = properties;
        //cổng thanh toán thêm trường mới thì vẫn phải nhận được tiền
        this.reader = jsonMapper.readerFor(SimulatorWebhook.class)
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.clock = clock;
    }

    //kiểm chữ ký trước khi đọc nội dung
    public void receive(String body, String signature) {
        if (!WebhookSignature.isValid(signature, body, clock.instant(), properties.webhookSecret())) {
            throw new ResponseStatusException(UNAUTHORIZED, "Webhook signature is missing, wrong or too old");
        }
        port.receive(toEvent(body));
    }

    private WebhookEvent toEvent(String body) {
        var webhook = read(body);
        if (webhook == null || !webhook.isComplete()) {
            throw new ResponseStatusException(BAD_REQUEST, "Webhook is missing a field");
        }
        var succeeded = switch (webhook.type()) {
            case "payment.succeeded" -> true;
            case "payment.failed" -> false;
            default -> throw new ResponseStatusException(BAD_REQUEST, "Webhook has an unknown type");
        };
        return new WebhookEvent(webhook.eventId(), webhook.sessionId(), body, new PaymentResult(
                succeeded, webhook.amount(), webhook.currency(), webhook.failureReason(), webhook.completedAt()));
    }

    private SimulatorWebhook read(String body) {
        try {
            return reader.readValue(body);
        } catch (JacksonException e) {
            throw new ResponseStatusException(BAD_REQUEST, "Webhook is not valid JSON", e);
        }
    }

}
