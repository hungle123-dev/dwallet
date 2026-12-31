package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.AbstractIT;
import com.dwallet.simulator.infrastructure.adapter.client.WebhookSignature;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static io.restassured.path.json.JsonPath.from;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheckoutIT extends AbstractIT {

    @ParameterizedTest
    @CsvSource({
            "pay, SUCCEEDED, payment.succeeded, , Đã thanh toán",
            "fail, FAILED, payment.failed, PAYMENT_DECLINED, Thanh toán thất bại"
    })
    void shouldFinishCheckoutAndAnnounceIt(String button, String status, String eventType, String reason, String message) {
        //given open page
        String id = openCheckout(reference, 500_000).extract().path("id");
        RestAssured.get("/checkout/{id}", id)
                .then()
                .statusCode(200)
                .body(containsString("500.000 ₫"))
                .body(containsString("/checkout/" + id + "/pay"));

        //when
        press(button, id).statusCode(302).header("Location", endsWith("/checkout/" + id));

        //then page shows the result without buttons
        RestAssured.get("/checkout/{id}", id)
                .then()
                .body(containsString(message))
                .body(not(containsString("<form")));
        var payment = givenCaller().get("/api/v1/payments/{reference}", reference)
                .then()
                .body("status", is(status))
                .extract();

        //and receiver gets a signed webhook
        var webhook = webhooksAfter(1).getFirst();
        var body = from(webhook.getBodyAsString());
        assertTrue(body.getString("eventId").startsWith("evt_"));
        assertEquals(eventType, body.getString("type"));
        assertEquals(id, body.getString("sessionId"));
        assertEquals(payment.path("providerRef"), body.getString("providerRef"));
        assertEquals(500_000, body.getLong("amount"));
        assertEquals("VND", body.getString("currency"));
        assertEquals(Instant.parse(payment.path("completedAt")), Instant.parse(body.getString("completedAt")));
        assertEquals(reason, body.getString("failureReason"));
        assertSignature(webhook);
    }

    @Test
    void shouldSendSameWebhookAgainUntilItIsAccepted() {
        RECEIVER.stubFor(post(urlEqualTo("/webhook")).inScenario("down")
                .whenScenarioStateIs(Scenario.STARTED).willReturn(serverError()).willSetStateTo("up"));
        RECEIVER.stubFor(post(urlEqualTo("/webhook")).inScenario("down")
                .whenScenarioStateIs("up").willReturn(ok()));

        press("pay", openCheckout(reference, 500_000).extract().path("id"));

        var webhooks = webhooksAfter(2);
        assertEquals(webhooks.get(0).getBodyAsString(), webhooks.get(1).getBodyAsString());
        //signed again, because the receiver rejects old signatures
        assertSignature(webhooks.get(1));
        assertNotEquals(webhooks.get(0).getHeader("X-Signature"), webhooks.get(1).getHeader("X-Signature"));

        //accepted, so nothing more is sent
        await().during(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(5)).until(() -> webhooks().size() == 2);
    }

    @Test
    void shouldKeepFirstResultWhenBothButtonsArePressedAtOnce() throws Exception {
        String id = openCheckout(reference, 500_000).extract().path("id");
        var barrier = new CyclicBarrier(8);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 8; i++) {
                var button = i % 2 == 0 ? "pay" : "fail";
                executor.submit(() -> {
                    barrier.await();
                    return press(button, id).statusCode(302);
                });
            }
        }
        String status = givenCaller().get("/api/v1/payments/{reference}", reference).path("status");

        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).until(() -> webhooks().size() == 1);
        assertEquals(status.equals("SUCCEEDED") ? "payment.succeeded" : "payment.failed",
                from(webhooks().getFirst().getBodyAsString()).getString("type"));
    }

    @Test
    void shouldAnswerNotFoundForUnknownCheckout() {
        RestAssured.get("/checkout/sess_unknown").then().statusCode(404);
        press("pay", "sess_unknown").statusCode(404);

        //a payout has no page
        String payoutId = payOut(reference, 100_000).extract().path("id");
        RestAssured.get("/checkout/{id}", payoutId).then().statusCode(404);
    }

    private List<LoggedRequest> webhooksAfter(int count) {
        await().atMost(Duration.ofSeconds(10)).until(() -> webhooks().size() == count);
        return webhooks();
    }

    private List<LoggedRequest> webhooks() {
        return RECEIVER.findAll(postRequestedFor(urlEqualTo("/webhook")));
    }

    private void assertSignature(LoggedRequest webhook) {
        var signature = webhook.getHeader("X-Signature");
        var sentAt = Instant.ofEpochSecond(Long.parseLong(signature.substring(2, signature.indexOf(','))));
        assertTrue(Duration.between(sentAt, Instant.now()).abs().toSeconds() < 60);
        assertEquals(WebhookSignature.sign(webhook.getBodyAsString(), sentAt, WEBHOOK_SECRET), signature);
    }

}
