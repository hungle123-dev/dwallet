package com.dwallet.payment.infrastructure.adapter.job;

import com.dwallet.payment.AbstractIT;
import com.dwallet.payment.application.domain.model.Currency;
import com.dwallet.payment.application.domain.model.PaymentResult;
import com.dwallet.payment.application.domain.service.PaymentRecorder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentCheckIT extends AbstractIT {

    @Autowired
    private PaymentRecorder recorder;

    @BeforeEach
    void openPayment() {
        openCheckout(500_000).statusCode(200);
    }

    @Test
    void shouldFindPaymentWhoseWebhookWasLost() {
        simulatorReports(okJson(payment("SUCCEEDED", 500_000)));
        waitedFor(Duration.ofMinutes(6));

        paymentService.checkPending();
        //webhook tới muộn không được báo lần nữa
        deliver(webhook("evt_" + UUID.randomUUID(), "payment.succeeded", 500_000)).statusCode(200);

        assertEquals("SUCCEEDED", status());
        assertEquals(List.of("PaymentSucceeded"), events());
        assertNull(nextCheckAt());
    }

    @Test
    void shouldRecordFailureReportedByProvider() {
        simulatorReports(okJson(payment("FAILED", 500_000)));
        waitedFor(Duration.ofMinutes(6));

        paymentService.checkPending();

        assertEquals("FAILED", status());
        assertEquals(List.of("PaymentFailed"), events());
    }

    @Test
    void shouldNotAskBeforeItIsTime() {
        paymentService.checkPending();

        SIMULATOR.verify(0, getRequestedFor(urlEqualTo("/api/v1/payments/" + transactionId)));
    }

    @Test
    void shouldAskAgainLaterWhenNobodyPaid() {
        simulatorReports(okJson(payment("PENDING", 500_000)));
        waitedFor(Duration.ofMinutes(60));

        paymentService.checkPending();

        assertEquals("PENDING", status());
        //đã chờ 60 phút nên 60 phút nữa mới hỏi lại
        assertTrue(nextCheckAt().isAfter(Instant.now().plus(Duration.ofMinutes(55))));
    }

    @Test
    void shouldStopAskingAfterOneDayButStillAcceptMoney() {
        simulatorReports(okJson(payment("PENDING", 500_000)));
        waitedFor(Duration.ofHours(25));

        paymentService.checkPending();

        assertNull(nextCheckAt());
        deliver(webhook("evt_" + UUID.randomUUID(), "payment.succeeded", 500_000)).statusCode(200);
        assertEquals("SUCCEEDED", status());
    }

    @Test
    void shouldAskAgainSoonWhenProviderDoesNotAnswer() {
        simulatorReports(aResponse().withStatus(503));
        waitedFor(Duration.ofHours(25));

        paymentService.checkPending();

        assertEquals("PENDING", status());
        assertTrue(nextCheckAt().isAfter(Instant.now().plus(Duration.ofMinutes(4))));
        assertFalse(nextCheckAt().isAfter(Instant.now().plus(Duration.ofMinutes(5))));
    }

    @Test
    void shouldKeepWaitingWhenProviderForgotPayment() {
        simulatorReports(aResponse().withStatus(404));
        waitedFor(Duration.ofMinutes(60));

        paymentService.checkPending();

        assertEquals("PENDING", status());
        assertTrue(nextCheckAt().isAfter(Instant.now().plus(Duration.ofMinutes(55))));
    }

    @Test
    void shouldNotReportSuccessWhenAmountIsDifferent() {
        simulatorReports(okJson(payment("SUCCEEDED", 400_000)));
        waitedFor(Duration.ofMinutes(60));

        paymentService.checkPending();

        assertEquals("PENDING", status());
        assertEquals(List.of(), events());
        assertTrue(nextCheckAt().isAfter(Instant.now().plus(Duration.ofMinutes(55))));
    }

    @Test
    void shouldRecordOnceWhenWebhookAndChecksComeTogether() throws Exception {
        var id = paymentId();
        var result = new PaymentResult(true, 500_000, Currency.VND, null, Instant.parse("2026-12-22T08:29:58Z"));

        var turn = new AtomicInteger();
        runTogether(() -> {
            if (turn.getAndIncrement() % 2 == 0) {
                //không gọi checkPending, vì nó chỉ ghi log khi lỗi nên test không biết
                recorder.finish(id, result);
            } else {
                deliver(webhook("evt_" + UUID.randomUUID(), "payment.succeeded", 500_000)).statusCode(200);
            }
            return null;
        });

        assertEquals("SUCCEEDED", status());
        assertEquals(List.of("PaymentSucceeded"), events());
    }

    //job hỏi lúc chưa trả tiền, nhưng webhook ghi kết quả trước khi job kịp dời giờ hỏi
    @Test
    void shouldNotPlanCheckForFinishedPayment() {
        deliver(webhook("evt_" + UUID.randomUUID(), "payment.succeeded", 500_000)).statusCode(200);
        var id = paymentId();

        recorder.planNextCheck(id);
        recorder.retryCheck(id);

        assertEquals("SUCCEEDED", status());
        assertNull(nextCheckAt());
    }

    private UUID paymentId() {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM payments WHERE transaction_id = ?", UUID.class, transactionId);
    }

    private void simulatorReports(ResponseDefinitionBuilder response) {
        SIMULATOR.stubFor(get(urlEqualTo("/api/v1/payments/" + transactionId)).willReturn(response));
    }

    private String payment(String status, long amount) {
        return """
                {"id":"%s","reference":"%s","providerRef":"%s","direction":"PAYIN","status":"%s",
                 "amount":{"amount":%d,"currency":"VND"},"createdAt":"2026-12-22T08:00:00Z"%s}
                """.formatted(sessionId, transactionId, providerRef, status, amount,
                status.equals("PENDING") ? "" : ",\"completedAt\":\"2026-12-22T08:29:58Z\"");
    }

    private void waitedFor(Duration age) {
        //giờ của máy chạy test, vì đồng hồ trong container có thể nhanh hơn
        var now = Instant.now();
        jdbcTemplate.update("UPDATE payments SET opened_at = ?, next_check_at = ? WHERE transaction_id = ?",
                Timestamp.from(now.minus(age)), Timestamp.from(now), transactionId);
    }

}
