package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.KycApplication;
import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.exception.KycAlreadySubmittedException;
import com.dwallet.user.application.exception.NotOnboardedException;
import com.dwallet.user.application.port.KycRepositoryPort;
import com.dwallet.user.application.port.KycWebPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import com.dwallet.user.application.usecase.ReviewKyc;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;

@Slf4j
@Service
@AllArgsConstructor
public class KycService implements KycWebPort, ReviewKyc {

    //giả lập thời gian người thật xem hồ sơ
    private static final Duration REVIEW_AFTER = Duration.ofSeconds(10);

    private static final int BATCH = 100;

    private final UserRepositoryPort userPort;

    private final KycRepositoryPort kycPort;

    private final KycReviewer reviewer;

    private final Clock clock;

    //khóa user trước khi xem trạng thái, để nộp hai lần cùng lúc không thành hai hồ sơ
    @Override
    @Transactional
    public User submit(KycApplication application) {
        var user = userPort.lock(application.userId()).orElseThrow(NotOnboardedException::new);
        switch (user.getKycStatus()) {
            case PENDING, VERIFIED -> throw new KycAlreadySubmittedException(user.getKycStatus());
            case NONE, REJECTED -> {
                kycPort.create(application, clock.instant());
                userPort.changeKycStatus(user.getId(), KycStatus.PENDING);
            }
        }
        return userPort.read(user.getId()).orElseThrow();
    }

    @Override
    public void reviewPending() {
        for (var id : kycPort.findPendingBefore(clock.instant().minus(REVIEW_AFTER), BATCH)) {
            try {
                reviewer.review(id);
            } catch (RuntimeException e) {
                //hồ sơ vẫn chờ duyệt, lần chạy sau làm lại; không in lỗi vì nó có thể kèm dữ liệu của hồ sơ
                log.warn("Could not review KYC submission {}: {}", id, e.getClass().getSimpleName());
            }
        }
    }

}
