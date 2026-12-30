package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.transaction.AbstractIT;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith(OutputCaptureExtension.class)
class TransferIT extends AbstractIT {

    private static final String PIN = "739164";

    private static final String FACE_CHECK = "token-of-face-check";

    private final UUID sender = UUID.randomUUID();

    private final UUID recipient = UUID.randomUUID();

    @BeforeEach
    void stubServices() {
        SERVICES.stubFor(get(urlPathEqualTo("/internal/users"))
                .withQueryParam("phone", equalTo("+84900000002"))
                .willReturn(okJson(user(recipient, "Bob T***"))));
        SERVICES.stubFor(post(urlEqualTo(pinPath())).willReturn(okJson(user(sender, "Alice N***"))));
        ledgerAnswers(aResponse().withStatus(201));
    }

    @Test
    void shouldMoveMoneyAndReturnCompletedTransfer() {
        var key = UUID.randomUUID();

        String transactionId = transfer(key, request(150_000))
                .statusCode(200)
                .body("status", is("COMPLETED"))
                .body("type", is("TRANSFER"))
                .body("amount.amount", is(150_000))
                .body("fee.amount", is(0))
                .body("counterparty.userId", is(recipient.toString()))
                .body("counterparty.maskedName", is("Bob T***"))
                .body("completedAt", notNullValue())
                .extract().path("transactionId");

        //the ledger gets the transaction id as reference, with the token of this service
        SERVICES.verify(postRequestedFor(urlEqualTo("/internal/postings"))
                .withHeader("Authorization", equalTo("Bearer service-token"))
                .withRequestBody(equalToJson("""
                        {"referenceId":"%s","postingType":"TRANSFER","ownerId":"%s","counterpartyOwnerId":"%s",
                         "amount":{"amount":150000,"currency":"VND"},"description":"lunch"}
                        """.formatted(transactionId, sender, recipient))));
        assertEquals(List.of("PROCESSING", "COMPLETED"), historyOf(transactionId));
    }

    @Test
    void shouldReturnSameTransferWhenRequestIsSentAgain() {
        var key = UUID.randomUUID();
        String first = transfer(key, request(150_000)).extract().path("transactionId");

        transfer(key, request(150_000))
                .statusCode(200)
                .body("transactionId", is(first));

        SERVICES.verify(1, postRequestedFor(urlEqualTo("/internal/postings")));
        SERVICES.verify(1, postRequestedFor(urlEqualTo(pinPath())));
    }

    @Test
    void shouldRejectKeyUsedForDifferentBody() {
        var key = UUID.randomUUID();
        transfer(key, request(150_000)).statusCode(200);

        transfer(key, request(200_000))
                .statusCode(422)
                .body("code", is("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void shouldMoveMoneyOnceWhenSameRequestRunsManyTimesAtOnce() throws Exception {
        var key = UUID.randomUUID();

        var ids = new ArrayList<String>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<Response>>();
            for (int i = 0; i < 8; i++) {
                futures.add(executor.submit(() -> send(key, request(150_000))));
            }
            for (var future : futures) {
                ids.add(future.get().then().extract().path("transactionId"));
            }
        }

        assertEquals(1, ids.stream().distinct().count(), ids.toString());
        SERVICES.verify(1, postRequestedFor(urlEqualTo("/internal/postings")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSUFFICIENT_FUNDS", "WALLET_LOCKED", "WALLET_NOT_FOUND"})
    void shouldFailTransferThatLedgerRejects(String code) {
        ledgerAnswers(aResponse().withStatus(422)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"" + code + "\",\"detail\":\"Account 123 has a problem\"}"));
        var key = UUID.randomUUID();

        transfer(key, request(150_000))
                .statusCode(422)
                .body("code", is(code))
                .body("detail", is("Transfer was rejected, no money was moved"))
                .body("transactionId", notNullValue());

        //sending it again gives the same answer without trying again
        transfer(key, request(150_000)).statusCode(422).body("code", is(code));
        SERVICES.verify(1, postRequestedFor(urlEqualTo("/internal/postings")));
    }

    @ParameterizedTest
    @CsvSource({
            "503, 0",
            "500, 0",
            "403, 0",
            "201, 3000"
    })
    void shouldAcceptTransferWhenResultIsUnknown(int status, int delay) {
        ledgerAnswers(aResponse().withStatus(status).withFixedDelay(delay));
        var key = UUID.randomUUID();

        String transactionId = transfer(key, request(150_000))
                .statusCode(202)
                .body("status", is("PROCESSING"))
                .body("completedAt", nullValue())
                .extract().path("transactionId");

        transfer(key, request(150_000)).statusCode(202).body("transactionId", is(transactionId));
        assertEquals(List.of("PROCESSING"), historyOf(transactionId));
    }

    @ParameterizedTest
    @CsvSource({
            "422, INVALID_PIN",
            "422, PIN_NOT_SET",
            "422, INVALID_FACE_CHECK",
            "423, PIN_LOCKED",
            "404, NOT_ONBOARDED"
    })
    void shouldPassOnAnswerAboutPinWithoutCreatingTransaction(int status, String code) {
        SERVICES.stubFor(post(urlEqualTo(pinPath())).willReturn(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"" + code + "\",\"detail\":\"message\",\"remainingAttempts\":3}")));

        transfer(UUID.randomUUID(), request(150_000))
                .statusCode(status)
                .body("code", is(code))
                .body("remainingAttempts", is(3));

        assertEquals(0, transactionsOfSender());
        SERVICES.verify(0, postRequestedFor(urlEqualTo("/internal/postings")));
    }

    @Test
    void shouldAllowSameKeyAfterWrongPin() {
        var key = UUID.randomUUID();
        SERVICES.stubFor(post(urlEqualTo(pinPath())).willReturn(aResponse().withStatus(422)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"INVALID_PIN\",\"detail\":\"message\"}")));
        transfer(key, request(150_000)).statusCode(422);

        SERVICES.stubFor(post(urlEqualTo(pinPath())).willReturn(okJson(user(sender, "Alice N***"))));

        transfer(key, request(150_000)).statusCode(200);
    }

    @Test
    void shouldAskToRetryWhenUserServiceIsUnavailable() {
        SERVICES.stubFor(post(urlEqualTo(pinPath())).willReturn(aResponse().withStatus(503)));

        transfer(UUID.randomUUID(), request(150_000))
                .statusCode(503)
                .body("code", is("DEPENDENCY_UNAVAILABLE"));

        assertEquals(0, transactionsOfSender());
    }

    @Test
    void shouldRejectUnknownRecipient() {
        SERVICES.stubFor(get(urlPathEqualTo("/internal/users")).willReturn(aResponse().withStatus(404)));

        transfer(UUID.randomUUID(), request(150_000))
                .statusCode(422)
                .body("code", is("RECIPIENT_NOT_FOUND"));
    }

    @Test
    void shouldRequireVerifiedSender() {
        SERVICES.stubFor(post(urlEqualTo(pinPath())).willReturn(okJson(user(sender, "Alice N***", "PENDING"))));

        transfer(UUID.randomUUID(), request(150_000))
                .statusCode(422)
                .body("code", is("KYC_REQUIRED"));

        assertEquals(0, transactionsOfSender());
        assertEquals(0, usedToday());
        SERVICES.verify(0, postRequestedFor(urlEqualTo("/internal/postings")));
    }

    @Test
    void shouldSendToRecipientWhoIsNotVerified() {
        SERVICES.stubFor(get(urlPathEqualTo("/internal/users")).willReturn(okJson(user(recipient, "Bob T***", "NONE"))));

        transfer(UUID.randomUUID(), request(150_000)).statusCode(200);
    }

    @Test
    void shouldStopAtDailyLimit() {
        transfer(UUID.randomUUID(), withFaceCheck(20_000_000)).statusCode(200);
        transfer(UUID.randomUUID(), withFaceCheck(20_000_000)).statusCode(200);

        transfer(UUID.randomUUID(), withFaceCheck(10_000_001))
                .statusCode(422)
                .body("code", is("LIMIT_EXCEEDED"));
        assertEquals(2, transactionsOfSender());

        //what is left can still be sent
        transfer(UUID.randomUUID(), withFaceCheck(10_000_000)).statusCode(200);
        assertEquals(50_000_000, usedToday());
        assertEquals(50_000_000, usedThisMonth());
    }

    @Test
    void shouldStopAtMonthlyLimit() {
        jdbcTemplate.update("INSERT INTO monthly_limit_usage VALUES (?, date_trunc('month', now() AT TIME ZONE "
                + "'Asia/Ho_Chi_Minh')::date, 95000000)", sender);

        transfer(UUID.randomUUID(), request(5_000_001))
                .statusCode(422)
                .body("code", is("LIMIT_EXCEEDED"))
                .body("detail", is("Amount is over what is left of this month's limit"));
        //nothing is taken from the day either
        assertEquals(0, usedToday());
        assertEquals(0, transactionsOfSender());

        transfer(UUID.randomUUID(), request(5_000_000)).statusCode(200);
        assertEquals(100_000_000, usedThisMonth());
    }

    @Test
    void shouldAskForFaceCheckAboveTenMillion() {
        var key = UUID.randomUUID();
        transfer(UUID.randomUUID(), request(10_000_000)).statusCode(200);

        transfer(key, request(10_000_001))
                .statusCode(422)
                .body("code", is("FACE_CHECK_REQUIRED"));
        assertEquals(1, transactionsOfSender());
        assertEquals(10_000_000, usedToday());
        assertEquals(10_000_000, usedThisMonth());

        //same key works again with a face check, and the token goes to user-service
        transfer(key, withFaceCheck(10_000_001)).statusCode(200);
        SERVICES.verify(1, postRequestedFor(urlEqualTo(pinPath())).withRequestBody(equalToJson(
                "{\"pin\":\"" + PIN + "\",\"faceCheckToken\":\"" + FACE_CHECK + "\"}")));
    }

    @Test
    void shouldAskForFaceCheckWhenDayGoesAboveTwentyMillion() {
        transfer(UUID.randomUUID(), request(10_000_000)).statusCode(200);
        transfer(UUID.randomUUID(), request(10_000_000)).statusCode(200);

        transfer(UUID.randomUUID(), request(1_000)).statusCode(422).body("code", is("FACE_CHECK_REQUIRED"));

        transfer(UUID.randomUUID(), withFaceCheck(1_000)).statusCode(200);
    }

    @Test
    void shouldNotAvoidFaceCheckByRunningSmallTransfersAtOnce() throws Exception {
        var responses = sendTogether(6, request(5_000_000));

        assertEquals(4, responses.stream().filter(response -> response.statusCode() == 200).count());
        assertEquals(2, responses.stream()
                .filter(response -> "FACE_CHECK_REQUIRED".equals(response.path("code"))).count());
        assertEquals(20_000_000, usedToday());
        assertEquals(20_000_000, usedThisMonth());
    }

    @Test
    void shouldGiveBackLimitOfRejectedTransfer() {
        ledgerAnswers(aResponse().withStatus(422).withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"INSUFFICIENT_FUNDS\"}"));

        transfer(UUID.randomUUID(), request(2_000_000)).statusCode(422);

        assertEquals(0, usedToday());
        assertEquals(0, usedThisMonth());
    }

    @Test
    void shouldKeepLimitWhileResultIsUnknown() {
        ledgerAnswers(aResponse().withStatus(503));

        transfer(UUID.randomUUID(), request(2_000_000)).statusCode(202);

        assertEquals(2_000_000, usedToday());
        assertEquals(2_000_000, usedThisMonth());
    }

    @Test
    void shouldNotPassDailyLimitWhenTransfersRunAtOnce() throws Exception {
        transfer(UUID.randomUUID(), withFaceCheck(20_000_000)).statusCode(200);
        transfer(UUID.randomUUID(), withFaceCheck(20_000_000)).statusCode(200);

        var statuses = sendTogether(6, withFaceCheck(10_000_000)).stream().map(Response::statusCode).toList();

        assertEquals(1, statuses.stream().filter(status -> status == 200).count(), statuses.toString());
        assertEquals(5, statuses.stream().filter(status -> status == 422).count(), statuses.toString());
        assertEquals(50_000_000, usedToday());
    }

    @Test
    void shouldRequireIdempotencyKey() {
        givenUser(sender)
                .contentType("application/json")
                .body(request(150_000))
                .post("/api/v1/transfers")
                .then()
                .statusCode(400)
                .body("code", is("IDEMPOTENCY_KEY_MISSING"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "\"recipientPhone\":\"+84900000002\"|\"recipientPhone\":\"0900000002\"",
            "\"amount\":150000|\"amount\":1500.5",
            "\"currency\":\"VND\"|\"currency\":\"USD\"",
            "\"pin\":\"739164\"|\"pin\":\"73916\"",
            "\"description\":\"lunch\"|\"unknown\":1"
    })
    void shouldRejectMalformedRequest(String part, String replacement) {
        givenUser(sender)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json")
                .body(json(150_000).replace(part, replacement))
                .post("/api/v1/transfers")
                .then()
                .statusCode(400)
                .body("code", is("VALIDATION_ERROR"));
        SERVICES.verify(0, postRequestedFor(urlEqualTo("/internal/postings")));
    }

    @Test
    void shouldNeverLogOrStorePinAndFaceCheck(CapturedOutput output) {
        transfer(UUID.randomUUID(), withFaceCheck(150_000)).statusCode(200);
        ledgerAnswers(aResponse().withStatus(503));
        transfer(UUID.randomUUID(), request(150_000)).statusCode(202);

        for (var secret : List.of(PIN, FACE_CHECK)) {
            assertFalse(output.getAll().contains(secret));
            assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM transactions t WHERE t::text LIKE '%" + secret + "%'", Integer.class));
        }
    }

    private String pinPath() {
        return "/internal/users/" + sender + "/pin/verify";
    }

    private void ledgerAnswers(ResponseDefinitionBuilder response) {
        SERVICES.stubFor(post(urlEqualTo("/internal/postings")).willReturn(response));
    }

    private String user(UUID id, String maskedName) {
        return user(id, maskedName, "VERIFIED");
    }

    private String user(UUID id, String maskedName, String kycStatus) {
        return "{\"id\":\"%s\",\"maskedName\":\"%s\",\"kycStatus\":\"%s\",\"extra\":1}"
                .formatted(id, maskedName, kycStatus);
    }

    private String json(long amount) {
        return """
                {"recipientPhone":"+84900000002","amount":{"amount":%d,"currency":"VND"},\
                "description":"lunch","pin":"%s"}""".formatted(amount, PIN);
    }

    private Map<String, Object> request(long amount) {
        return Map.of("recipientPhone", "+84900000002",
                "amount", Map.of("amount", amount, "currency", "VND"),
                "description", "lunch",
                "pin", PIN);
    }

    private Map<String, Object> withFaceCheck(long amount) {
        var request = new HashMap<>(request(amount));
        request.put("faceCheckToken", FACE_CHECK);
        return request;
    }

    //mỗi request một Idempotency-Key
    private List<Response> sendTogether(int count, Map<String, Object> body) throws Exception {
        var barrier = new CyclicBarrier(count);
        var responses = new ArrayList<Response>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<Response>>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> {
                    barrier.await();
                    return send(UUID.randomUUID(), body);
                }));
            }
            for (var future : futures) {
                responses.add(future.get());
            }
        }
        return responses;
    }

    private Response send(UUID key, Map<String, Object> body) {
        return givenUser(sender)
                .header("Idempotency-Key", key.toString())
                .contentType("application/json")
                .body(body)
                .post("/api/v1/transfers");
    }

    private ValidatableResponse transfer(UUID key, Map<String, Object> body) {
        return send(key, body).then();
    }

    private List<String> historyOf(String transactionId) {
        return jdbcTemplate.queryForList(
                "SELECT to_status FROM transaction_status_history WHERE transaction_id = ?::uuid ORDER BY created_at",
                String.class, transactionId);
    }

    private long usedToday() {
        return jdbcTemplate.queryForObject("SELECT coalesce(sum(used_amount), 0) FROM limit_usage WHERE user_id = ?",
                Long.class, sender);
    }

    private long usedThisMonth() {
        return jdbcTemplate.queryForObject(
                "SELECT coalesce(sum(used_amount), 0) FROM monthly_limit_usage WHERE user_id = ?", Long.class, sender);
    }

    private int transactionsOfSender() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM transactions WHERE user_id = ?",
                Integer.class, sender);
    }

}
