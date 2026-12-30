package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.AbstractIT;
import com.dwallet.user.application.domain.model.KycApplication;
import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.service.KycReviewer;
import com.dwallet.user.application.domain.service.KycService;
import io.restassured.RestAssured;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(OutputCaptureExtension.class)
class FaceCheckIT extends AbstractIT {

    private static final String PIN = "281947";

    private static final String FACE = "face of the verified user";

    @Autowired
    private KycService kycService;

    @Autowired
    private KycReviewer reviewer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldGiveTokenThatWorksOnce(CapturedOutput output) {
        //given
        var user = verifiedUser();
        var response = checkFace(user, FACE).statusCode(201).extract();
        String token = response.path("faceCheckToken");
        var lifetime = OffsetDateTime.parse(response.path("expiresAt"));
        assertTrue(lifetime.isAfter(OffsetDateTime.now().plusMinutes(4)));
        assertTrue(lifetime.isBefore(OffsetDateTime.now().plusMinutes(6)));

        //when used twice
        verifyPin(user, PIN, token).statusCode(200).body("kycStatus", equalTo("VERIFIED"));
        verifyPin(user, PIN, token).statusCode(422).body("code", equalTo("INVALID_FACE_CHECK"));

        //then neither token nor face is in the log
        assertFalse(output.getAll().contains(token));
        assertFalse(output.getAll().contains(FACE));
    }

    @Test
    void shouldStoreOnlyHashOfToken() {
        var user = verifiedUser();
        var token = tokenOf(user);

        var stored = jdbcTemplate.queryForObject(
                "SELECT f::text FROM face_checks f WHERE user_id = ?", String.class, user.id());

        assertFalse(stored.contains(token));
    }

    @Test
    void shouldKeepTokenWhenPinIsWrong() {
        var user = verifiedUser();
        var token = tokenOf(user);

        verifyPin(user, "000001", token).statusCode(422).body("code", equalTo("INVALID_PIN"));

        verifyPin(user, PIN, token).statusCode(200);
    }

    @Test
    void shouldClearWrongPinCountEvenWhenTokenIsInvalid() {
        var user = verifiedUser();
        verifyPin(user, "000001", null).statusCode(422).body("remainingAttempts", equalTo(4));

        verifyPin(user, PIN, "unknown").statusCode(422).body("code", equalTo("INVALID_FACE_CHECK"));

        verifyPin(user, "000001", null).statusCode(422).body("remainingAttempts", equalTo(4));
    }

    @Test
    void shouldRejectExpiredToken() {
        var user = verifiedUser();
        var token = tokenOf(user);
        jdbcTemplate.update("UPDATE face_checks SET expires_at = now() - interval '1 second' WHERE user_id = ?",
                user.id());

        verifyPin(user, PIN, token).statusCode(422).body("code", equalTo("INVALID_FACE_CHECK"));
    }

    @Test
    void shouldRejectTokenOfSomeoneElse() {
        var token = tokenOf(verifiedUser());
        var other = verifiedUser();
        tokenOf(other);

        verifyPin(other, PIN, token).statusCode(422).body("code", equalTo("INVALID_FACE_CHECK"));
    }

    @Test
    void shouldReplaceEarlierToken() {
        var user = verifiedUser();
        var first = tokenOf(user);
        var second = tokenOf(user);

        verifyPin(user, PIN, first).statusCode(422).body("code", equalTo("INVALID_FACE_CHECK"));
        verifyPin(user, PIN, second).statusCode(200);
    }

    @Test
    void shouldAcceptTokenOnceWhenRequestsRunAtTheSameTime() throws Exception {
        var user = verifiedUser();
        var token = tokenOf(user);
        var barrier = new CyclicBarrier(6);
        var service = givenService();

        var statuses = new ArrayList<Integer>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<Response>>();
            for (int i = 0; i < 6; i++) {
                futures.add(executor.submit(() -> {
                    barrier.await();
                    return RestAssured.given()
                            .spec(service)
                            .contentType("application/json")
                            .body(Map.of("pin", PIN, "faceCheckToken", token))
                            .post("/internal/users/{id}/pin/verify", user.id());
                }));
            }
            for (var future : futures) {
                statuses.add(future.get().statusCode());
            }
        }

        assertEquals(1, statuses.stream().filter(status -> status == 200).count(), statuses.toString());
        assertEquals(5, statuses.stream().filter(status -> status == 422).count(), statuses.toString());
    }

    @Test
    void shouldRejectDifferentFace() {
        var user = verifiedUser();

        checkFace(user, "someone else").statusCode(422).body("code", equalTo("FACE_NOT_MATCHED"));
    }

    @Test
    void shouldRequireVerifiedIdentity() {
        var user = onboardedUser();
        checkFace(user, FACE).statusCode(422).body("code", equalTo("KYC_REQUIRED"));

        //a submission that is not reviewed yet is not enough
        kycService.submit(new KycApplication(user.id(), "Alice Nguyen", randomIdNumber(), FACE));
        checkFace(user, FACE).statusCode(422).body("code", equalTo("KYC_REQUIRED"));
    }

    @Test
    void shouldRequireProfile() {
        checkFace(newUser(), FACE).statusCode(404).body("code", equalTo("NOT_ONBOARDED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"faceSample\":\"\"}"})
    void shouldRejectMissingFace(String body) {
        givenToken("USER", verifiedUser())
                .contentType("application/json")
                .body(body)
                .post("/api/v1/users/me/face-checks")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    private NewUser onboardedUser() {
        var user = newUser();
        userService.onboard(user);
        return user;
    }

    private NewUser verifiedUser() {
        var user = onboardedUser();
        kycService.submit(new KycApplication(user.id(), "Alice Nguyen", randomIdNumber(), FACE));
        reviewer.review(jdbcTemplate.queryForObject(
                "SELECT id FROM kyc_submissions WHERE user_id = ?", UUID.class, user.id()));
        givenToken("USER", user)
                .contentType("application/json")
                .body(Map.of("pin", PIN))
                .put("/api/v1/users/me/pin")
                .then()
                .statusCode(204);
        return user;
    }

    private String randomIdNumber() {
        return "%012d".formatted(ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
    }

    private String tokenOf(NewUser user) {
        return checkFace(user, FACE).statusCode(201).extract().path("faceCheckToken");
    }

    private ValidatableResponse checkFace(NewUser user, String faceSample) {
        return givenToken("USER", user)
                .contentType("application/json")
                .body(Map.of("faceSample", faceSample))
                .post("/api/v1/users/me/face-checks")
                .then();
    }

    private ValidatableResponse verifyPin(NewUser user, String pin, String token) {
        var body = new HashMap<String, Object>(Map.of("pin", pin));
        if (token != null) {
            body.put("faceCheckToken", token);
        }
        return givenService()
                .contentType("application/json")
                .body(body)
                .post("/internal/users/{id}/pin/verify", user.id())
                .then();
    }

    private RequestSpecification givenService() {
        return givenToken("INTERNAL_SERVICE", UUID.randomUUID(), Map.of());
    }

}
