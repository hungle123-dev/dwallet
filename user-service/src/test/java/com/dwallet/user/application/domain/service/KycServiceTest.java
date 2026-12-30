package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.port.KycRepositoryPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KycServiceTest {

    private final KycRepositoryPort kycPort = mock(KycRepositoryPort.class);

    private final KycReviewer reviewer = mock(KycReviewer.class);

    private final KycService service = new KycService(mock(UserRepositoryPort.class), kycPort, reviewer,
            Clock.fixed(Instant.parse("2026-12-30T08:30:10Z"), ZoneOffset.UTC));

    @Test
    void shouldReviewOtherSubmissionsWhenOneFails() {
        //given two submissions waiting for 10 seconds, the first cannot be reviewed
        var broken = UUID.randomUUID();
        var good = UUID.randomUUID();
        when(kycPort.findPendingBefore(eq(Instant.parse("2026-12-30T08:30:00Z")), anyInt()))
                .thenReturn(List.of(broken, good));
        doThrow(new DataIntegrityViolationException("taken")).when(reviewer).review(broken);

        //when they are reviewed
        service.reviewPending();

        //then the second one is not held back
        verify(reviewer).review(good);
    }

}
