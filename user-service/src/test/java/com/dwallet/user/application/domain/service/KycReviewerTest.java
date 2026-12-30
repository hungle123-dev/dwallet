package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.KycRejectReason;
import com.dwallet.user.application.domain.model.KycSubmission;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.port.KycRepositoryPort;
import com.dwallet.user.application.port.UserEventPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static com.dwallet.user.application.domain.model.KycRejectReason.ID_NUMBER_TAKEN;
import static com.dwallet.user.application.domain.model.KycRejectReason.INVALID_ID_NUMBER;
import static com.dwallet.user.application.domain.model.KycStatus.REJECTED;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KycReviewerTest {

    private static final Instant NOW = Instant.parse("2026-12-30T08:30:00Z");

    private static final String ID_NUMBER = "001099012345";

    private final UserRepositoryPort userPort = mock(UserRepositoryPort.class);

    private final KycRepositoryPort kycPort = mock(KycRepositoryPort.class);

    private final UserEventPort eventPort = mock(UserEventPort.class);

    private final KycReviewer reviewer = new KycReviewer(
            userPort, kycPort, eventPort, Clock.fixed(NOW, ZoneOffset.UTC));

    private final User user = User.builder().id(UUID.randomUUID()).build();

    @Test
    void shouldVerifyUserAndTakeNameFromIdentityCard() {
        var submission = pending(ID_NUMBER);

        reviewer.review(submission.id());

        verify(kycPort).verify(submission.id(), NOW);
        verify(userPort).verify(user.getId(), "Nguyễn Văn An");
        verify(eventPort).kycVerified(user);
    }

    @ParameterizedTest
    @ValueSource(strings = {"00109901234", "0010990123456", "00109901234a", "001099 012345", "٠٠١٠٩٩٠١٢٣٤٥"})
    void shouldRejectIdNumberThatIsNotTwelveDigits(String idNumber) {
        var submission = pending(idNumber);

        reviewer.review(submission.id());

        verifyRejected(submission, INVALID_ID_NUMBER);
    }

    @Test
    void shouldRejectIdNumberOfAnotherUser() {
        var submission = pending(ID_NUMBER);
        when(kycPort.isIdNumberVerified(ID_NUMBER)).thenReturn(true);

        reviewer.review(submission.id());

        verifyRejected(submission, ID_NUMBER_TAKEN);
    }

    @Test
    void shouldSkipSubmissionThatIsNoLongerPending() {
        var id = UUID.randomUUID();
        when(kycPort.lockPending(id)).thenReturn(Optional.empty());

        reviewer.review(id);

        verifyNoInteractions(userPort, eventPort);
    }

    private void verifyRejected(KycSubmission submission, KycRejectReason reason) {
        verify(kycPort).reject(submission.id(), reason, NOW);
        verify(userPort).changeKycStatus(user.getId(), REJECTED);
        verify(eventPort).kycRejected(user, reason);
    }

    private KycSubmission pending(String idNumber) {
        var submission = new KycSubmission(UUID.randomUUID(), user.getId(), "Nguyễn Văn An", idNumber);
        when(kycPort.lockPending(submission.id())).thenReturn(Optional.of(submission));
        when(userPort.read(user.getId())).thenReturn(Optional.of(user));
        return submission;
    }

}
