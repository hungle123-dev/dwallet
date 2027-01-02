package com.dwallet.payment.infrastructure.adapter.web;

import com.dwallet.payment.api.WebhooksApi;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
public class WebhookController implements WebhooksApi {

    private final WebhookWebAdapter adapter;

    @Override
    public ResponseEntity<Void> receiveSimulatorWebhook(String body, String signature) {
        adapter.receive(body, signature);
        return ResponseEntity.ok().build();
    }

}
