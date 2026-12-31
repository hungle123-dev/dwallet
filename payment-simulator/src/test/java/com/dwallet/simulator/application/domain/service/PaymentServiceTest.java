package com.dwallet.simulator.application.domain.service;

import com.dwallet.simulator.application.domain.model.Payment;
import com.dwallet.simulator.application.domain.model.PaymentStatus;
import com.dwallet.simulator.application.domain.model.SimulatorSettings;
import com.dwallet.simulator.application.port.WebhookPort;
import com.dwallet.simulator.infrastructure.adapter.persistence.InMemoryPaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class PaymentServiceTest {

    private final WebhookPort webhooks = mock(WebhookPort.class);

    @Test
    void shouldKeepFirstResultOfCheckout() {
        var service = service(0, "2026-03-01T03:00:00Z");
        var id = service.openCheckout("ref", 500_000).id();

        service.finishCheckout(id, true);
        var second = service.finishCheckout(id, false).orElseThrow();

        assertEquals(PaymentStatus.SUCCEEDED, second.status());
        verify(webhooks, times(1)).announce(any());
    }

    @Test
    void shouldNotAnnouncePayout() {
        service(0, "2026-03-01T03:00:00Z").payOut("ref", 100_000);

        verify(webhooks, never()).announce(any());
    }

    @Test
    void shouldRepeatPayoutResult() {
        //with this rate, a new decision each time would soon differ
        var service = service(0.5, "2026-03-01T03:00:00Z");
        var first = service.payOut("ref", 100_000);

        for (int i = 0; i < 50; i++) {
            assertEquals(first, service.payOut("ref", 100_000));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "2026-03-01T16:59:59Z, 2026-03-01",
            "2026-03-01T17:00:00Z, 2026-03-02"
    })
    void shouldSettleOnDayInVietnam(String completedAt, LocalDate day) {
        var service = service(0, completedAt);
        var payment = service.payOut("ref", 100_000);

        assertEquals(List.of(payment), service.readSettlement(day));
        assertEquals(List.<Payment>of(), service.readSettlement(day.minusDays(1)));
        assertEquals(List.<Payment>of(), service.readSettlement(day.plusDays(1)));
        assertTrue(payment.providerRef().startsWith("SIM-" + day.toString().replace("-", "") + "-"));
    }

    @Test
    void shouldReportWrongAmountOnlyInSettlement() {
        var service = service(new SimulatorSettings(1, Duration.ZERO, false, true), "2026-03-01T03:00:00Z");
        service.payOut("ref-1", 100_000);
        service.payOut("ref-2", 200_000);

        var difference = service.readSettlement(LocalDate.of(2026, 3, 1)).stream().mapToLong(Payment::amount).sum() - 300_000;

        assertEquals(1_000, difference);
        assertEquals(100_000, service.read("ref-1").orElseThrow().amount());
        assertEquals(200_000, service.read("ref-2").orElseThrow().amount());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.1, 1.1, Double.NaN})
    void shouldRejectWrongFailureRate(double rate) {
        assertThrows(IllegalArgumentException.class, () -> new SimulatorSettings(rate, Duration.ZERO, false, false));
    }

    private PaymentService service(double failureRate, String now) {
        return service(new SimulatorSettings(failureRate, Duration.ZERO, false, false), now);
    }

    private PaymentService service(SimulatorSettings settings, String now) {
        return new PaymentService(new InMemoryPaymentRepository(), webhooks, settings,
                Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }

}
