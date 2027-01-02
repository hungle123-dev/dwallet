package com.dwallet.payment.application.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.dwallet.payment.application.domain.model.PaymentStatus.CREATED;
import static com.dwallet.payment.application.domain.model.PaymentStatus.FAILED;
import static com.dwallet.payment.application.domain.model.PaymentStatus.PENDING;
import static com.dwallet.payment.application.domain.model.PaymentStatus.SUCCEEDED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaymentTest {

    private static final Instant OPENED_AT = Instant.parse("2026-12-22T08:00:00Z");

    private static final CheckoutSession SESSION = new CheckoutSession("sess_1", "SIM-1", "http://localhost/1");

    @ParameterizedTest
    @EnumSource
    void shouldOnlyMoveToAllowedStatus(PaymentStatus from) {
        var allowed = Map.of(CREATED, Set.of(PENDING), PENDING, Set.of(SUCCEEDED, FAILED));

        for (var to : PaymentStatus.values()) {
            assertEquals(allowed.getOrDefault(from, Set.of()).contains(to), from.canMoveTo(to), from + " to " + to);
        }
    }

    @Test
    void shouldKeepResultOfProvider() {
        var payment = payment(PENDING);

        payment.finish(result(false));

        assertEquals(FAILED, payment.getStatus());
        assertEquals("PAYMENT_DECLINED", payment.getFailureReason());
        assertEquals(OPENED_AT.plusSeconds(60), payment.getProviderCompletedAt());
        assertNull(payment.getNextCheckAt());
    }

    @Test
    void shouldNotFinishTwice() {
        var payment = payment(SUCCEEDED);

        assertThrows(IllegalStateException.class, () -> payment.finish(result(false)));
        assertEquals(SUCCEEDED, payment.getStatus());
    }

    @Test
    void shouldCheckFirstTimeFiveMinutesAfterOpening() {
        var payment = payment(CREATED);

        payment.open(SESSION, OPENED_AT.plusSeconds(2));

        assertEquals(PENDING, payment.getStatus());
        assertEquals(SESSION, payment.getSession());
        assertEquals(OPENED_AT.plusSeconds(2), payment.getOpenedAt());
        assertEquals(OPENED_AT.plusSeconds(302), payment.getNextCheckAt());
    }

    //số phút tính từ lúc mở phiên
    @ParameterizedTest
    @CsvSource({
            "5, 10",
            "10, 20",
            "719, 1438",
            "721, 1440",
            "1439, 1440"
    })
    void shouldCheckLessAndLessOften(long checkedAfter, long nextAfter) {
        var payment = payment(PENDING);

        payment.planNextCheck(OPENED_AT.plus(Duration.ofMinutes(checkedAfter)));

        assertEquals(OPENED_AT.plus(Duration.ofMinutes(nextAfter)), payment.getNextCheckAt());
    }

    @Test
    void shouldStopCheckingAfterOneDay() {
        var payment = payment(PENDING);

        payment.planNextCheck(OPENED_AT.plus(Duration.ofHours(24)));

        assertNull(payment.getNextCheckAt());
    }

    private PaymentResult result(boolean succeeded) {
        return new PaymentResult(succeeded, 500_000, Currency.VND, succeeded ? null : "PAYMENT_DECLINED",
                OPENED_AT.plusSeconds(60));
    }

    private Payment payment(PaymentStatus status) {
        return Payment.builder()
                .id(UUID.randomUUID())
                .status(status)
                .openedAt(OPENED_AT)
                .nextCheckAt(OPENED_AT)
                .build();
    }

}
