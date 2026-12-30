package com.dwallet.user.infrastructure.adapter.job;

import com.dwallet.user.application.usecase.ReviewKyc;
import lombok.AllArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class KycReviewJob {

    private final ReviewKyc reviewKyc;

    @Scheduled(fixedDelay = 1_000)
    public void reviewPendingSubmissions() {
        reviewKyc.reviewPending();
    }

}
