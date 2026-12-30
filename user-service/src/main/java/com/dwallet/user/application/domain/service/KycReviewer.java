package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.KycRejectReason;
import com.dwallet.user.application.domain.model.KycSubmission;
import com.dwallet.user.application.port.KycRepositoryPort;
import com.dwallet.user.application.port.UserEventPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import static com.dwallet.user.application.domain.model.KycRejectReason.ID_NUMBER_TAKEN;
import static com.dwallet.user.application.domain.model.KycRejectReason.INVALID_ID_NUMBER;
import static com.dwallet.user.application.domain.model.KycStatus.REJECTED;

@Service
@AllArgsConstructor
public class KycReviewer {

    private final UserRepositoryPort userPort;

    private final KycRepositoryPort kycPort;

    private final UserEventPort eventPort;

    private final Clock clock;

    /**
     * Mỗi hồ sơ một transaction. Hai người cùng nộp một số CCCD và được duyệt cùng lúc thì database chỉ nhận một;
     * hồ sơ kia được duyệt lại ở lần chạy sau và bị từ chối.
     */
    @Transactional
    public void review(UUID id) {
        //trống nếu instance khác đang duyệt hoặc đã duyệt xong
        kycPort.lockPending(id).ifPresent(submission -> rejectReason(submission).ifPresentOrElse(
                reason -> reject(submission, reason),
                () -> verify(submission)));
    }

    private Optional<KycRejectReason> rejectReason(KycSubmission submission) {
        if (!submission.hasValidIdNumber()) {
            return Optional.of(INVALID_ID_NUMBER);
        }
        return kycPort.isIdNumberVerified(submission.idNumber()) ? Optional.of(ID_NUMBER_TAKEN) : Optional.empty();
    }

    private void verify(KycSubmission submission) {
        kycPort.verify(submission.id(), clock.instant());
        userPort.verify(submission.userId(), submission.fullName());
        eventPort.kycVerified(userPort.read(submission.userId()).orElseThrow());
    }

    private void reject(KycSubmission submission, KycRejectReason reason) {
        kycPort.reject(submission.id(), reason, clock.instant());
        userPort.changeKycStatus(submission.userId(), REJECTED);
        eventPort.kycRejected(userPort.read(submission.userId()).orElseThrow(), reason);
    }

}
