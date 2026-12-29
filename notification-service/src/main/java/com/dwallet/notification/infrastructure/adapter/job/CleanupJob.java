package com.dwallet.notification.infrastructure.adapter.job;

import com.dwallet.notification.application.usecase.ForgetNotifications;
import lombok.AllArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class CleanupJob {

    private final ForgetNotifications forgetNotifications;

    @Scheduled(cron = "0 0 3 * * *")
    public void forgetOldNotifications() {
        forgetNotifications.forgetOld();
    }

}
