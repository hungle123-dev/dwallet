package com.dwallet.payment.application.domain.service;

import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.exception.ProviderUnavailableException;
import com.dwallet.payment.application.port.PaymentProviderPort;
import com.dwallet.payment.application.port.PaymentRepositoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRecorder recorder;

    @Mock
    private PaymentRepositoryPort repositoryPort;

    @Mock
    private PaymentProviderPort providerPort;

    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-12-22T08:00:00Z"), ZoneOffset.UTC);

    @InjectMocks
    private PaymentService service;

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

        //when they are checked
        service.checkPending();

        //then no answer does not count as an answer, and the broken one leaves the front of the queue
        verify(recorder).retryCheck(broken.getId());
        verify(recorder).retryCheck(unanswered.getId());
        verify(recorder).planNextCheck(waiting.getId());
        verifyNoMoreInteractions(recorder);
    }

    private Payment payment() {
        return Payment.builder().id(UUID.randomUUID()).build();
    }

}
