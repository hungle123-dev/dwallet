package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.transaction.AbstractIT;
import com.dwallet.transaction.application.port.RecoveryPort;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RecoveryIT extends AbstractIT {

    private static final String LEDGER = "/internal/postings";

    private final UUID sender = UUID.randomUUID();

    @Autowired
    private RecoveryPort recovery;

    @BeforeEach
    void stubUserService() {
        SERVICES.stubFor(get(urlPathEqualTo("/internal/users")).willReturn(okJson(user(UUID.randomUUID()))));
        SERVICES.stubFor(post(urlEqualTo("/internal/users/" + sender + "/pin/verify"))
                .willReturn(okJson(user(sender))));
    }

    @Test
    void shouldCompleteWhenSecondAttemptSucceeds() {
        //first call times out
        ledgerAnswersInTurn(aResponse().withStatus(201).withFixedDelay(3_000), aResponse().withStatus(200));

        transfer(UUID.randomUUID()).statusCode(200).body("status", is("COMPLETED"));

        SERVICES.verify(2, postRequestedFor(urlEqualTo(LEDGER)));
    }

    @Test
    void shouldFinishTransferAfterLedgerComesBack() {
        //given transfer made while the ledger is down
        ledgerAnswers(aResponse().withStatus(503));
        var key = UUID.randomUUID();
        String id = transfer(key).statusCode(202).extract().path("transactionId");

        //a recent transaction is left alone
        ledgerAnswers(aResponse().withStatus(201));
        recovery.recoverStuck();
        assertEquals("PROCESSING", statusOf(id));

        //when it has been stuck for more than five minutes
        makeOld(id, "updated_at", "6 minutes");
        recovery.recoverStuck();

        assertEquals("COMPLETED", statusOf(id));
        transfer(key).statusCode(200).body("transactionId", is(id));
    }

    @Test
    void shouldNotFailTransferThatMayStillBeRecorded() {
        //first call times out, so the ledger may record it after rejecting the second one
        ledgerAnswersInTurn(aResponse().withStatus(201).withFixedDelay(3_000),
                aResponse().withStatus(422).withBody("{\"code\":\"INSUFFICIENT_FUNDS\"}")
                        .withHeader("Content-Type", "application/problem+json"));

        String id = transfer(UUID.randomUUID()).statusCode(202).extract().path("transactionId");

        //the ledger did record the first call
        ledgerAnswers(aResponse().withStatus(200));
        makeOld(id, "updated_at", "6 minutes");
        recovery.recoverStuck();
        assertEquals("COMPLETED", statusOf(id));
    }

    @Test
    void shouldKeepKeyOfTransferThatIsStillProcessing() {
        ledgerAnswers(aResponse().withStatus(503));
        var key = UUID.randomUUID();
        String id = transfer(key).statusCode(202).extract().path("transactionId");

        makeOld(id, "created_at", "25 hours");
        recovery.forgetOldIdempotencyKeys();

        transfer(key).statusCode(202).body("transactionId", is(id));
    }

    @Test
    void shouldReleaseLimitOnceWhenTwoJobsRunAtOnce() throws Exception {
        ledgerAnswers(aResponse().withStatus(503));
        String first = transfer(UUID.randomUUID()).statusCode(202).extract().path("transactionId");
        transfer(UUID.randomUUID()).statusCode(202);

        //only the first one is old enough to be recovered
        makeOld(first, "updated_at", "6 minutes");
        ledgerAnswers(aResponse().withStatus(422).withFixedDelay(200)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"WALLET_LOCKED\"}"));
        try (var jobs = Executors.newFixedThreadPool(2)) {
            jobs.invokeAll(List.of(Executors.callable(recovery::recoverStuck),
                    Executors.callable(recovery::recoverStuck)));
        }

        assertEquals("FAILED", statusOf(first));
        assertEquals(10_000, jdbcTemplate.queryForObject(
                "SELECT used_amount FROM limit_usage WHERE user_id = ?", Long.class, sender));
    }

    @Test
    void shouldNotOpenBreakerForWrongPins() {
        SERVICES.stubFor(post(urlEqualTo("/internal/users/" + sender + "/pin/verify")).willReturn(aResponse()
                .withStatus(422)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"INVALID_PIN\",\"detail\":\"Wrong PIN\"}")));
        for (int i = 0; i < 12; i++) {
            transfer(UUID.randomUUID()).statusCode(422);
        }

        stubUserService();
        ledgerAnswers(aResponse().withStatus(201));

        transfer(UUID.randomUUID()).statusCode(200);
    }

    @Test
    void shouldAskForLookupAgainButNeverForPinCheck() {
        SERVICES.stubFor(post(urlEqualTo("/internal/users/" + sender + "/pin/verify"))
                .willReturn(aResponse().withStatus(500)));
        transfer(UUID.randomUUID()).statusCode(503);
        SERVICES.verify(1, postRequestedFor(urlEqualTo("/internal/users/" + sender + "/pin/verify")));

        SERVICES.resetRequests();
        SERVICES.stubFor(get(urlPathEqualTo("/internal/users")).willReturn(aResponse().withStatus(500)));
        transfer(UUID.randomUUID()).statusCode(503);
        SERVICES.verify(3, getRequestedFor(urlPathEqualTo("/internal/users")));
    }

    @Test
    void shouldStopCallingLedgerThatKeepsFailing() {
        ledgerAnswers(aResponse().withStatus(503));
        //three attempts each, the breaker opens after ten failures
        for (int i = 0; i < 4; i++) {
            transfer(UUID.randomUUID()).statusCode(202);
        }

        transfer(UUID.randomUUID())
                .statusCode(503)
                .body("code", is("DEPENDENCY_UNAVAILABLE"));

        SERVICES.verify(10, postRequestedFor(urlEqualTo(LEDGER)));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM transactions WHERE user_id = ?", Integer.class, sender));
    }

    @Test
    void shouldAllowKeyAgainAfterOneDay() {
        ledgerAnswers(aResponse().withStatus(201));
        var key = UUID.randomUUID();
        String first = transfer(key).statusCode(200).extract().path("transactionId");

        makeOld(first, "created_at", "25 hours");
        recovery.forgetOldIdempotencyKeys();

        transfer(key).statusCode(200).body("transactionId", not(first));
        assertEquals("COMPLETED", statusOf(first));
    }

    private void ledgerAnswers(ResponseDefinitionBuilder response) {
        SERVICES.stubFor(post(urlEqualTo(LEDGER)).willReturn(response));
    }

    private void ledgerAnswersInTurn(ResponseDefinitionBuilder first, ResponseDefinitionBuilder then) {
        SERVICES.stubFor(post(urlEqualTo(LEDGER)).inScenario("ledger")
                .whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("second")
                .willReturn(first));
        SERVICES.stubFor(post(urlEqualTo(LEDGER)).inScenario("ledger")
                .whenScenarioStateIs("second")
                .willReturn(then));
    }

    private ValidatableResponse transfer(UUID key) {
        return givenUser(sender)
                .header("Idempotency-Key", key.toString())
                .contentType("application/json")
                .body(Map.of("recipientPhone", "+84900000002",
                        "amount", Map.of("amount", 10_000, "currency", "VND"),
                        "pin", "739164"))
                .post("/api/v1/transfers")
                .then();
    }

    private String user(UUID id) {
        return "{\"id\":\"%s\",\"maskedName\":\"Bob T***\",\"kycStatus\":\"VERIFIED\"}".formatted(id);
    }

    private void makeOld(String transactionId, String column, String age) {
        jdbcTemplate.update("UPDATE transactions SET " + column + " = now() - CAST(? AS interval) WHERE id = ?::uuid",
                age, transactionId);
    }

    private String statusOf(String transactionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM transactions WHERE id = ?::uuid", String.class, transactionId);
    }

}
