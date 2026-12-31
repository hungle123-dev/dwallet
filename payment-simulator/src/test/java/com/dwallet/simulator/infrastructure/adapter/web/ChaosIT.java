package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.AbstractIT;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.time.Instant;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@TestPropertySource(properties = {
        "SIMULATOR_FAILURE_RATE=1.0",
        "SIMULATOR_WEBHOOK_DELAY_MS=1500",
        "SIMULATOR_DUPLICATE_WEBHOOK=true"
})
class ChaosIT extends AbstractIT {

    @Test
    void shouldFailPayout() {
        payOut(reference, 100_000)
                .statusCode(200)
                .body("status", is("FAILED"))
                .body("failureReason", is("BANK_ACCOUNT_INVALID"));
    }

    @Test
    void shouldSendWebhookLateAndTwice() {
        String id = openCheckout(reference, 500_000).extract().path("id");
        var paidAt = Instant.now();
        press("pay", id).statusCode(302);

        var request = postRequestedFor(urlEqualTo("/webhook"));
        await().atMost(Duration.ofSeconds(10)).until(() -> RECEIVER.findAll(request).size() == 2);

        var webhooks = RECEIVER.findAll(request);
        assertEquals(webhooks.get(0).getBodyAsString(), webhooks.get(1).getBodyAsString());
        assertTrue(webhooks.stream().allMatch(webhook ->
                webhook.getLoggedDate().toInstant().isAfter(paidAt.plusMillis(1_400))));
    }

}
