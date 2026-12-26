package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.AbstractIT;
import com.dwallet.user.application.domain.model.NewUser;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith(OutputCaptureExtension.class)
class PinIT extends AbstractIT {

    private static final String PIN = "281947";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSetPinAndVerifyIt() {
        var user = userWithPin();

        verifyPin(user, PIN)
                .statusCode(200)
                .body("id", equalTo(user.id().toString()))
                .body("maskedName", equalTo("Alice N***"))
                .body("kycStatus", equalTo("NONE"));
    }

    @Test
    void shouldChangePinOnlyWithCurrentOne() {
        var user = userWithPin();

        changePin(user, Map.of("pin", "539201")).statusCode(400);
        changePin(user, Map.of("pin", "539201", "currentPin", "000001"))
                .statusCode(422)
                .body("code", equalTo("INVALID_PIN"))
                .body("remainingAttempts", equalTo(4));
        changePin(user, Map.of("pin", "539201", "currentPin", PIN)).statusCode(204);

        verifyPin(user, "539201").statusCode(200);
        verifyPin(user, PIN).statusCode(422);
    }

    @Test
    void shouldLockAfterFiveWrongAttemptsAndOpenAfterThirtyMinutes() {
        var user = userWithPin();

        //the counter is saved even though every request fails
        for (int remaining = 4; remaining > 0; remaining--) {
            verifyPin(user, "000001").statusCode(422).body("remainingAttempts", equalTo(remaining));
        }
        verifyPin(user, "000001")
                .statusCode(423)
                .body("code", equalTo("PIN_LOCKED"))
                .body("lockedUntil", notNullValue());
        verifyPin(user, PIN).statusCode(423);

        //when the lock expires
        jdbcTemplate.update("UPDATE transaction_pins SET locked_until = now() - interval '1 second' WHERE user_id = ?",
                user.id());

        verifyPin(user, PIN).statusCode(200);
    }

    @Test
    void shouldGiveOnlyFiveGuessesWhenTheyRunAtOnce() throws Exception {
        var user = userWithPin();
        var service = givenService();

        var statuses = new ArrayList<Integer>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<Response>>();
            for (int i = 0; i < 10; i++) {
                futures.add(executor.submit(() -> io.restassured.RestAssured.given()
                        .spec(service)
                        .contentType("application/json")
                        .body(Map.of("pin", "000001"))
                        .post("/internal/users/{id}/pin/verify", user.id())));
            }
            for (var future : futures) {
                statuses.add(future.get().statusCode());
            }
        }

        assertEquals(4, statuses.stream().filter(status -> status == 422).count(), statuses.toString());
        assertEquals(6, statuses.stream().filter(status -> status == 423).count(), statuses.toString());
    }

    @Test
    void shouldRejectWeakOrMalformedPin() {
        var user = onboardedUser();

        changePin(user, Map.of("pin", "123456")).statusCode(422).body("code", equalTo("WEAK_PIN"));
        changePin(user, Map.of("pin", "12345")).statusCode(400);
        changePin(user, Map.of("pin", "abcdef")).statusCode(400);
        verifyPin(user, PIN).statusCode(422).body("code", equalTo("PIN_NOT_SET"));
    }

    @Test
    void shouldOnlyLetServicesVerifyPin() {
        var user = userWithPin();

        givenToken("USER", user)
                .contentType("application/json")
                .body(Map.of("pin", PIN))
                .post("/internal/users/{id}/pin/verify", user.id())
                .then()
                .statusCode(403);
    }

    @Test
    void shouldNeverLogPin(CapturedOutput output) {
        var user = onboardedUser();

        changePin(user, Map.of("pin", "739164")).statusCode(204);
        verifyPin(user, "739164").statusCode(200);
        verifyPin(user, "640285").statusCode(422);
        changePin(user, Map.of("pin", "5820473")).statusCode(400);

        for (var pin : List.of("739164", "640285", "5820473")) {
            assertFalse(output.getAll().contains(pin), "PIN found in log");
        }
    }

    private NewUser onboardedUser() {
        var user = newUser();
        userService.onboard(user);
        return user;
    }

    private NewUser userWithPin() {
        var user = onboardedUser();
        changePin(user, Map.of("pin", PIN)).statusCode(204);
        return user;
    }

    private io.restassured.specification.RequestSpecification givenService() {
        return givenToken("INTERNAL_SERVICE", UUID.randomUUID(), Map.of());
    }

    private ValidatableResponse changePin(NewUser user, Map<String, String> body) {
        return givenToken("USER", user)
                .contentType("application/json")
                .body(body)
                .put("/api/v1/users/me/pin")
                .then();
    }

    private ValidatableResponse verifyPin(NewUser user, String pin) {
        return givenService()
                .contentType("application/json")
                .body(Map.of("pin", pin))
                .post("/internal/users/{id}/pin/verify", user.id())
                .then();
    }

}
