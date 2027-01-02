package com.dwallet.payment.infrastructure.adapter.web;

import com.dwallet.payment.AbstractIT;
import com.github.tomakehurst.wiremock.http.Fault;
import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentIT extends AbstractIT {

    @Test
    void shouldOpenCheckoutWithTransactionAsReference() {
        openCheckout(500_000)
                .statusCode(200)
                .body("paymentId", notNullValue())
                .body("checkoutUrl", is(checkoutUrl()));

        SIMULATOR.verify(postRequestedFor(urlEqualTo("/api/v1/checkout-sessions"))
                .withHeader("X-Api-Key", equalTo(API_KEY))
                .withRequestBody(equalToJson("""
                        {"reference":"%s","amount":{"amount":500000,"currency":"VND"}}
                        """.formatted(transactionId))));
        assertEquals("PENDING", status());
        assertEquals(providerRef, jdbcTemplate.queryForObject(
                "SELECT provider_ref FROM payments WHERE transaction_id = ?", String.class, transactionId));
    }

    @Test
    void shouldReturnSameCheckoutWhenRequestIsSentAgain() {
        String first = openCheckout(500_000).statusCode(200).extract().path("paymentId");

        openCheckout(500_000)
                .statusCode(200)
                .body("paymentId", is(first))
                .body("checkoutUrl", is(checkoutUrl()));

        SIMULATOR.verify(1, postRequestedFor(urlEqualTo("/api/v1/checkout-sessions")));
    }

    @Test
    void shouldRejectOtherAmountForSameTransaction() {
        openCheckout(500_000).statusCode(200);

        openCheckout(600_000).statusCode(422).body("code", is("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void shouldCreateOnePaymentWhenSameRequestRunsManyTimesAtOnce() throws Exception {
        List<String> ids = runTogether(() -> openCheckout(500_000).statusCode(200).extract().path("paymentId"));

        assertEquals(1, ids.stream().distinct().count(), ids.toString());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM payments WHERE transaction_id = ?", Integer.class, transactionId));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 409, 500, 503})
    void shouldContinueAfterProviderError(int status) {
        simulatorOpens(aResponse().withStatus(status));
        openCheckout(500_000).statusCode(503).body("code", is("DEPENDENCY_UNAVAILABLE"));
        assertEquals("CREATED", status());

        simulatorOpens(okJson(session()));
        openCheckout(500_000).statusCode(200).body("checkoutUrl", is(checkoutUrl()));
        assertEquals("PENDING", status());
    }

    @Test
    void shouldAskToTryAgainWhenProviderDoesNotAnswer() {
        simulatorOpens(okJson(session()).withFixedDelay(3_000));
        openCheckout(500_000).statusCode(503).body("code", is("DEPENDENCY_UNAVAILABLE"));

        simulatorOpens(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
        openCheckout(500_000).statusCode(503);

        simulatorOpens(okJson("{\"id\":\"sess_without_url\"}"));
        openCheckout(500_000).statusCode(503);

        simulatorOpens(okJson(session().replace("\"" + checkoutUrl() + "\"", "null")));
        openCheckout(500_000).statusCode(503);

        assertEquals("CREATED", status());
    }

    @Test
    void shouldStopCallingProviderThatKeepsFailing() {
        simulatorOpens(aResponse().withStatus(500));
        for (int i = 0; i < 12; i++) {
            openCheckout(500_000).statusCode(503).body("code", is("DEPENDENCY_UNAVAILABLE"));
        }

        SIMULATOR.verify(10, postRequestedFor(urlEqualTo("/api/v1/checkout-sessions")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1000.5", "1000000000001"})
    void shouldRejectBadAmount(String amount) {
        openCheckout(new BigDecimal(amount)).statusCode(400).body("code", is("VALIDATION_ERROR"));
    }

    @Test
    void shouldAcceptLargestAmountOfProvider() {
        openCheckout(1_000_000_000_000L).statusCode(200);
    }

    @Test
    void shouldOnlyAllowInternalServices() {
        RestAssured.given().contentType("application/json").body("{}").post("/internal/payments")
                .then().statusCode(401);
        for (var role : List.of("USER", "ADMIN")) {
            RestAssured.given().auth().oauth2(role).contentType("application/json").body("{}")
                    .post("/internal/payments")
                    .then().statusCode(403);
        }
    }

}
