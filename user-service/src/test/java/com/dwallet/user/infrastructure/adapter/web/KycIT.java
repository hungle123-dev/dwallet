package com.dwallet.user.infrastructure.adapter.web;

import com.dwallet.user.AbstractIT;
import com.dwallet.user.application.domain.model.KycApplication;
import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.domain.service.KycReviewer;
import com.dwallet.user.application.domain.service.KycService;
import com.dwallet.user.application.exception.KycAlreadySubmittedException;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(OutputCaptureExtension.class)
class KycIT extends AbstractIT {

    private static final String FACE = "face of the test user";

    @Autowired
    private KycService kycService;

    @Autowired
    private KycReviewer reviewer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final String idNumber = "%012d".formatted(ThreadLocalRandom.current().nextLong(1_000_000_000_000L));

    @Test
    void shouldVerifyUserAfterReview(CapturedOutput output) {
        //given user who submitted identity information
        var user = onboardedUser();
        submit(user, idNumber).then().statusCode(202).body("kycStatus", equalTo("PENDING"));
        assertStatus(user, "PENDING", "Alice Nguyen");

        //when review time has passed
        letReviewTimePass(user);

        //then user is verified under the name of the identity card
        awaitStatus(user, KycStatus.VERIFIED);
        assertStatus(user, "VERIFIED", "Nguyễn Thị Lan");

        //and one event is announced
        assertEquals(List.of("PENDING VERIFIED null " + user.email()), kycEventsOf(user));

        //and id number and face are neither stored nor logged as plain text
        var stored = jdbcTemplate.queryForObject(
                "SELECT encode(id_number_encrypted, 'escape') || s::text FROM kyc_submissions s WHERE user_id = ?",
                String.class, user.id());
        assertFalse(stored.contains(idNumber));
        assertFalse(stored.contains(FACE));
        assertFalse(output.getAll().contains(idNumber));
        assertFalse(output.getAll().contains(FACE));
    }

    @Test
    void shouldNotReviewBeforeTimeHasPassed() {
        var user = onboardedUser();
        submit(user, idNumber);

        kycService.reviewPending();

        assertStatus(user, "PENDING", "Alice Nguyen");
    }

    @Test
    void shouldLetRejectedUserSubmitAgain() {
        //given user rejected because of the id number
        var user = onboardedUser();
        submit(user, "12345").then().statusCode(202);
        letReviewTimePass(user);
        awaitStatus(user, KycStatus.REJECTED);
        assertStatus(user, "REJECTED", "Alice Nguyen");
        assertEquals(List.of("PENDING REJECTED INVALID_ID_NUMBER " + user.email()), kycEventsOf(user));

        //when correct number is submitted, then user is verified
        submit(user, idNumber).then().statusCode(202);
        letReviewTimePass(user);
        awaitStatus(user, KycStatus.VERIFIED);
    }

    @Test
    void shouldNotSubmitWhilePendingOrVerified() {
        var user = onboardedUser();
        submit(user, idNumber).then().statusCode(202);

        submit(user, idNumber).then().statusCode(409).body("code", equalTo("INVALID_STATE_TRANSITION"));
        letReviewTimePass(user);
        awaitStatus(user, KycStatus.VERIFIED);
        submit(user, idNumber).then().statusCode(409).body("code", equalTo("INVALID_STATE_TRANSITION"));

        assertEquals(1, submissionsOf(user));
    }

    @Test
    void shouldAcceptOneOfManySubmissionsSentAtTheSameTime() throws Exception {
        var user = onboardedUser();
        var application = new KycApplication(user.id(), "Nguyễn Thị Lan", idNumber, FACE);

        var outcomes = runTogether(List.<Callable<?>>of(
                () -> kycService.submit(application),
                () -> kycService.submit(application),
                () -> kycService.submit(application)));

        assertEquals(1, outcomes.stream().filter(User.class::isInstance).count());
        assertEquals(2, outcomes.stream().filter(KycAlreadySubmittedException.class::isInstance).count());
        assertEquals(1, submissionsOf(user));
    }

    @Test
    void shouldVerifyIdNumberForOneUserOnly() throws Exception {
        //given two users with the same id number
        var first = onboardedUser();
        var second = onboardedUser();
        submit(first, idNumber).then().statusCode(202);
        submit(second, idNumber).then().statusCode(202);
        var firstId = submissionOf(first);
        var secondId = submissionOf(second);

        //when both are reviewed at the same time
        var outcomes = runTogether(List.<Callable<?>>of(() -> review(firstId), () -> review(secondId)));

        //then at most one fails, and only because the other took the number
        assertTrue(outcomes.stream().filter(DataIntegrityViolationException.class::isInstance).count() <= 1);

        //and in the end one is verified and the other is rejected
        letReviewTimePass(first);
        letReviewTimePass(second);
        await().atMost(Duration.ofSeconds(20)).until(() -> List.of(statusOf(first), statusOf(second)).stream()
                .sorted().toList().equals(List.of(KycStatus.VERIFIED, KycStatus.REJECTED)));
        assertEquals(1, kycEventsOf(first).size());
        assertEquals(1, kycEventsOf(second).size());
    }

    @Test
    void shouldReviewSubmissionOnceWhenInstancesRunAtTheSameTime() throws Exception {
        var user = onboardedUser();
        submit(user, idNumber).then().statusCode(202);
        var id = submissionOf(user);

        var outcomes = runTogether(List.<Callable<?>>of(() -> review(id), () -> review(id), () -> review(id)));

        assertTrue(outcomes.stream().noneMatch(Exception.class::isInstance));
        assertEquals(1, kycEventsOf(user).size());
    }

    @Test
    void shouldNotRenameVerifiedUser() {
        var user = onboardedUser();
        submit(user, idNumber).then().statusCode(202);
        letReviewTimePass(user);
        awaitStatus(user, KycStatus.VERIFIED);

        givenToken("USER", user)
                .contentType("application/json; charset=utf-8")
                .body("{\"fullName\":\"Someone Else\"}")
                .patch("/api/v1/users/me")
                .then()
                .statusCode(422)
                .body("code", equalTo("NAME_VERIFIED"));
        assertStatus(user, "VERIFIED", "Nguyễn Thị Lan");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"fullName\":\" \",\"idNumber\":\"001099012345\",\"faceSample\":\"x\"}",
            "{\"fullName\":\"Lan\",\"idNumber\":\"\",\"faceSample\":\"x\"}",
            "{\"fullName\":\"Lan\",\"idNumber\":\"001099012345001099012345\",\"faceSample\":\"x\"}",
            "{\"fullName\":\"Lan\",\"idNumber\":\"001099012345\"}"
    })
    void shouldRejectIncompleteSubmission(String body) {
        var user = onboardedUser();

        submitBody(user, body).then().statusCode(400).body("code", equalTo("VALIDATION_ERROR"));
        assertStatus(user, "NONE", "Alice Nguyen");
    }

    @Test
    void shouldNotAcceptSubmissionOfUserWithoutProfile() {
        submit(newUser(), idNumber).then().statusCode(404).body("code", equalTo("NOT_ONBOARDED"));
    }

    private NewUser onboardedUser() {
        var user = newUser();
        userService.onboard(user);
        return user;
    }

    private Response submit(NewUser user, String number) {
        return submitBody(user, """
                {"fullName":"Nguyễn Thị Lan","idNumber":"%s","faceSample":"%s"}
                """.formatted(number, FACE));
    }

    private Response submitBody(NewUser user, String body) {
        return givenToken("USER", user)
                .contentType("application/json; charset=utf-8")
                .body(body)
                .post("/api/v1/users/me/kyc");
    }

    //job thật duyệt hồ sơ này ở lần chạy kế tiếp
    private void letReviewTimePass(NewUser user) {
        jdbcTemplate.update("UPDATE kyc_submissions SET created_at = created_at - interval '10 seconds' "
                + "WHERE user_id = ? AND status = 'PENDING'", user.id());
    }

    private Void review(UUID submissionId) {
        reviewer.review(submissionId);
        return null;
    }

    private void awaitStatus(NewUser user, KycStatus status) {
        await().atMost(Duration.ofSeconds(20)).until(() -> statusOf(user) == status);
    }

    private KycStatus statusOf(NewUser user) {
        return userService.read(user.id()).getKycStatus();
    }

    private void assertStatus(NewUser user, String status, String fullName) {
        givenToken("USER", user)
                .get("/api/v1/users/me")
                .then()
                .body("kycStatus", equalTo(status))
                .body("fullName", equalTo(fullName));
    }

    private UUID submissionOf(NewUser user) {
        return jdbcTemplate.queryForObject("SELECT id FROM kyc_submissions WHERE user_id = ?", UUID.class, user.id());
    }

    private int submissionsOf(NewUser user) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM kyc_submissions WHERE user_id = ?", Integer.class, user.id());
    }

    private List<String> kycEventsOf(NewUser user) {
        return jdbcTemplate.queryForList("""
                SELECT concat_ws(' ', p ->> 'oldStatus', p ->> 'newStatus', coalesce(p ->> 'reason', 'null'), p ->> 'email')
                FROM (SELECT seq, payload -> 'payload' AS p FROM outbox
                      WHERE aggregate_id = ? AND event_type = 'KycStatusChanged') AS events ORDER BY seq
                """, String.class, user.id());
    }

    //mỗi kết quả là giá trị trả về, hoặc lỗi nếu bị từ chối
    private List<Object> runTogether(List<Callable<?>> tasks) throws Exception {
        var barrier = new CyclicBarrier(tasks.size());
        try (var executor = Executors.newFixedThreadPool(tasks.size())) {
            var futures = tasks.stream().map(task -> executor.submit(() -> {
                barrier.await();
                return (Object) task.call();
            })).toList();
            var outcomes = new ArrayList<>();
            for (var future : futures) {
                try {
                    outcomes.add(future.get());
                } catch (ExecutionException e) {
                    outcomes.add(e.getCause());
                }
            }
            return outcomes;
        }
    }

}
