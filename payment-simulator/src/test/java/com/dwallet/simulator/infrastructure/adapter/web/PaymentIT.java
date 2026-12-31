package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.AbstractIT;
import com.dwallet.simulator.api.model.BankAccountDTO;
import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.OffsetDateTime;
import java.time.ZoneId;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith(OutputCaptureExtension.class)
class PaymentIT extends AbstractIT {

    @Test
    void shouldOpenOneCheckoutForEachReference() {
        String id = openCheckout(reference, 500_000)
                .statusCode(200)
                .body("id", startsWith("sess_"))
                .body("reference", is(reference))
                .body("providerRef", startsWith("SIM-"))
                .body("direction", is("PAYIN"))
                .body("status", is("PENDING"))
                .body("amount.amount", is(500_000))
                .body("completedAt", nullValue())
                .extract().path("id");

        openCheckout(reference, 500_000)
                .statusCode(200)
                .body("id", is(id))
                .body("checkoutUrl", is("http://localhost:8090/checkout/" + id));
    }

    @Test
    void shouldRejectReferenceOfDifferentPayment() {
        openCheckout(reference, 500_000).statusCode(200);

        openCheckout(reference, 600_000).statusCode(409);
        payOut(reference, 500_000).statusCode(409);
    }

    @Test
    void shouldPayOutOnceAndNeverLogTheAccount(CapturedOutput output) {
        String providerRef = payOut(reference, 100_000)
                .statusCode(200)
                .body("direction", is("PAYOUT"))
                .body("status", is("SUCCEEDED"))
                .body("checkoutUrl", nullValue())
                .body("completedAt", notNullValue())
                .extract().path("providerRef");

        payOut(reference, 100_000).statusCode(200).body("providerRef", is(providerRef));

        givenCaller().get("/api/v1/payments/{reference}", reference)
                .then()
                .statusCode(200)
                .body("providerRef", is(providerRef))
                .body("status", is("SUCCEEDED"));
        assertFalse(output.getAll().contains("0123456789"));
        assertFalse(new BankAccountDTO().accountNumber("0123456789").toString().contains("0123456789"));
    }

    @Test
    void shouldAnswerNotFoundForUnknownReference() {
        givenCaller().get("/api/v1/payments/{reference}", reference).then().statusCode(404);
    }

    @Test
    void shouldListFinishedPaymentsInSettlement() {
        var payout = payOut(reference, 100_000).extract();
        String providerRef = payout.path("providerRef");
        var day = OffsetDateTime.parse(payout.path("completedAt"))
                .atZoneSameInstant(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
        openCheckout(reference + "-open", 500_000);

        givenCaller().get("/api/v1/settlements/{date}", day.toString())
                .then()
                .statusCode(200)
                .contentType("text/csv")
                .body(startsWith("provider_ref,reference,direction,amount,currency,status,completed_at\n"))
                .body(containsString(providerRef + "," + reference + ",PAYOUT,100000,VND,SUCCEEDED,"))
                .body(not(containsString(reference + "-open")));

        givenCaller().get("/api/v1/settlements/2020-01-01")
                .then()
                .statusCode(200)
                .body(is("provider_ref,reference,direction,amount,currency,status,completed_at\n"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/payments/some", "/api/v1/settlements/2026-01-01"})
    void shouldRequireApiKey(String path) {
        RestAssured.get(path).then().statusCode(401);
        RestAssured.given().header("X-Api-Key", "wrong").get(path).then().statusCode(401);
    }

    @Test
    void shouldRejectMalformedRequest() {
        openCheckout("has,comma", 500_000).statusCode(400);
        openCheckout(reference, 0).statusCode(400);
        openCheckout(reference, 1500.5).statusCode(400);
        givenCaller().get("/api/v1/settlements/yesterday").then().statusCode(400);
    }

}
