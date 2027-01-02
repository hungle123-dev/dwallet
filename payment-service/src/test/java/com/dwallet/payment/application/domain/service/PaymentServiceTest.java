package com.dwallet.payment.application.domain.service;

import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.exception.ProviderUnavailableException;
import com.dwallet.payment.application.port.PaymentProviderPort;
import com.dwallet.payment.application.port.PaymentRepositoryPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private final PaymentRecorder recorder = mock(PaymentRecorder.class);

    private final PaymentRepositoryPort repositoryPort = mock(PaymentRepositoryPort.class);

    private final PaymentProviderPort providerPort = mock(PaymentProviderPort.class);

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-22T08:00:00Z"), ZoneOffset.UTC);

    private final PaymentService service = new PaymentService(recorder, repositoryPort, providerPort, clock);

    @Test
    void shouldCheckOtherPaymentsWhenOneFails() {
        //given one broken payment, one the provider does not answer about, one still waiting
        var broken = payment();
        var unanswered = payment();
        var waiting = payment();
        when(repositoryPort.findToCheck(any(), anyInt())).thenReturn(List.of(broken, unanswered, waiting));
        when(providerPort.findResult(broken)).thenThrow(new IllegalStateException("broken"));
        when(providerPort.findResult(unanswered))
                .thenThrow(new ProviderUnavailableException(new IllegalStateException("timeout")));
        when(providerPort.findResult(waiting)).thenReturn(Optional.empty());

        //and the broken one cannot even be postponed, for example because its row is locked
        doThrow(new IllegalStateException("locked")).when(recorder).retryCheck(broken.getId());

        //when they are checked
        service.checkPending();

        //then no answer does not count as an answer, and the broken one does not stop the others
        verify(recorder).retryCheck(broken.getId());
        verify(recorder).retryCheck(unanswered.getId());
        verify(recorder).planNextCheck(waiting.getId());
        verifyNoMoreInteractions(recorder);
    }

    private Payment payment() {
        return Payment.builder().id(UUID.randomUUID()).build();
    }

}
