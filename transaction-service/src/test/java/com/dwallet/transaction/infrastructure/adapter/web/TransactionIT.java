package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.transaction.AbstractIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

class TransactionIT extends AbstractIT {

    private static final String LIST = "/api/v1/transactions";

    private final UUID sender = UUID.randomUUID();

    private final UUID recipient = UUID.randomUUID();

    private String completed;

    private String failed;

    @BeforeEach
    void makeTransfers() {
        SERVICES.stubFor(get(urlPathEqualTo("/internal/users"))
                .willReturn(okJson(user(recipient, "Bob T***"))));
        SERVICES.stubFor(post(urlEqualTo("/internal/users/" + sender + "/pin/verify"))
                .willReturn(okJson(user(sender, "Alice N***"))));
        SERVICES.stubFor(post(urlEqualTo("/internal/postings")).willReturn(aResponse().withStatus(201)));
        completed = transfer(10_000, 200);
        SERVICES.stubFor(post(urlEqualTo("/internal/postings")).willReturn(aResponse()
                .withStatus(422)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("{\"code\":\"INSUFFICIENT_FUNDS\"}")));
        failed = transfer(20_000, 422);
    }

    @Test
    void shouldListOwnTransactionsNewestFirst() {
        givenUser(sender).get(LIST).then()
                .statusCode(200)
                .body("items.transactionId", contains(failed, completed))
                .body("items.direction", contains("OUT", "OUT"))
                .body("items[0].counterparty.maskedName", is("Bob T***"))
                .body("nextCursor", nullValue());
    }

    @Test
    void shouldShowRecipientOnlyCompletedTransactions() {
        givenUser(recipient).get(LIST).then()
                .statusCode(200)
                .body("items.transactionId", contains(completed))
                .body("items[0].direction", is("IN"))
                .body("items[0].counterparty.userId", is(sender.toString()))
                .body("items[0].counterparty.maskedName", is("Alice N***"));

        givenUser(recipient).get(LIST + "/" + completed).then()
                .statusCode(200)
                .body("direction", is("IN"));
        givenUser(recipient).get(LIST + "/" + failed).then().statusCode(404);
    }

    @Test
    void shouldHideTransactionsOfOtherUsers() {
        var stranger = UUID.randomUUID();

        givenUser(stranger).get(LIST).then().statusCode(200).body("items", empty());
        givenUser(stranger).get(LIST + "/" + completed).then()
                .statusCode(404)
                .body("code", is("RESOURCE_NOT_FOUND"));
    }

    @Test
    void shouldShowStatusHistory() {
        givenUser(sender).get(LIST + "/" + failed).then()
                .statusCode(200)
                .body("failureCode", is("INSUFFICIENT_FUNDS"))
                .body("history.status", contains("PROCESSING", "FAILED"))
                .body("history[1].reason", is("INSUFFICIENT_FUNDS"));
    }

    @Test
    void shouldFilterByStatusTypeAndDay() {
        givenUser(sender).get(LIST + "?status=COMPLETED&type=TRANSFER").then()
                .statusCode(200)
                .body("items.transactionId", contains(completed));
        givenUser(sender).get(LIST + "?to=2000-01-02").then().statusCode(200).body("items", empty());
        givenUser(sender).get(LIST + "?from=2000-01-01&to=9999-12-31").then()
                .statusCode(200)
                .body("items", hasSize(2));
    }

    @Test
    void shouldPageWithCursor() {
        String cursor = givenUser(sender).get(LIST + "?limit=1").then()
                .statusCode(200)
                .body("items.transactionId", contains(failed))
                .extract().path("nextCursor");

        givenUser(sender).get(LIST + "?limit=1&cursor=" + cursor).then()
                .statusCode(200)
                .body("items.transactionId", contains(completed))
                .body("nextCursor", nullValue());
    }

    @Test
    void shouldRejectBadParameters() {
        for (var query : List.of("?limit=0", "?limit=101", "?cursor=nonsense", cursorOf("2026-01-01T00:00:00Z"),
                cursorOf("+999999999-01-01T00:00:00Z|" + UUID.randomUUID()), "?status=DONE",
                "?type=TOPUP", "?from=2026-02-02&to=2026-02-01")) {
            givenUser(sender).get(LIST + query).then().statusCode(400);
        }
    }

    private String cursorOf(String value) {
        return "?cursor=" + Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes());
    }

    private String transfer(long amount, int expectedStatus) {
        return givenUser(sender)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType("application/json")
                .body(Map.of("recipientPhone", "+84900000002",
                        "amount", Map.of("amount", amount, "currency", "VND"),
                        "pin", "739164"))
                .post("/api/v1/transfers")
                .then()
                .statusCode(expectedStatus)
                .extract().path("transactionId");
    }

    private String user(UUID id, String name) {
        return "{\"id\":\"%s\",\"maskedName\":\"%s\",\"kycStatus\":\"VERIFIED\"}".formatted(id, name);
    }

}
