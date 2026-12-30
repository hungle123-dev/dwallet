package com.dwallet.notification.application.domain.service;

import com.dwallet.notification.application.domain.model.KycResult;
import com.dwallet.notification.application.domain.model.Notification;
import com.dwallet.notification.application.domain.model.Transfer;
import com.dwallet.notification.application.exception.EmailNotSentException;
import com.dwallet.notification.application.port.NotificationRepositoryPort;
import com.dwallet.notification.application.usecase.ForgetNotifications;
import com.dwallet.notification.application.usecase.GiveUpNotifications;
import com.dwallet.notification.application.usecase.NotifyKyc;
import com.dwallet.notification.application.usecase.NotifyTransfer;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.dwallet.notification.application.domain.model.Template.KYC_REJECTED;
import static com.dwallet.notification.application.domain.model.Template.KYC_VERIFIED;
import static com.dwallet.notification.application.domain.model.Template.TRANSFER_FAILED;
import static com.dwallet.notification.application.domain.model.Template.TRANSFER_RECEIVED;
import static com.dwallet.notification.application.domain.model.Template.TRANSFER_SENT;

@Slf4j
@Service
@AllArgsConstructor
public class NotificationService implements NotifyTransfer, NotifyKyc, GiveUpNotifications, ForgetNotifications {

    //lâu hơn thời gian Kafka và DLT giữ message, nên gửi lại message cũ cũng không thành email thứ hai
    private static final Duration LIFETIME = Duration.ofDays(90);

    private final NotificationRepositoryPort repositoryPort;

    private final NotificationSender sender;

    private final Clock clock;

    @Override
    public void transferCompleted(UUID eventId, Transfer transfer) {
        sendAll(transfer, List.of(
                new Notification(eventId, transfer.getSenderEmail(), TRANSFER_SENT),
                new Notification(eventId, transfer.getRecipientEmail(), TRANSFER_RECEIVED)));
    }

    //tiền chưa rời ví nên người nhận không cần biết
    @Override
    public void transferFailed(UUID eventId, Transfer transfer) {
        sendAll(transfer, List.of(new Notification(eventId, transfer.getSenderEmail(), TRANSFER_FAILED)));
    }

    @Override
    public void kycVerified(UUID eventId, String email, Instant reviewedAt) {
        sender.send(new Notification(eventId, email, KYC_VERIFIED), new KycResult(reviewedAt, null));
    }

    @Override
    public void kycRejected(UUID eventId, String email, Instant reviewedAt, String reason) {
        sender.send(new Notification(eventId, email, KYC_REJECTED), new KycResult(reviewedAt, reason));
    }

    @Override
    public void giveUp(UUID eventId) {
        repositoryPort.markFailed(eventId);
    }

    @Override
    public void forgetOld() {
        repositoryPort.deleteCreatedBefore(clock.instant().minus(LIFETIME));
    }

    //một người không nhận được thì vẫn gửi cho người còn lại, rồi mới báo lỗi để gọi lại
    private void sendAll(Transfer transfer, List<Notification> notifications) {
        EmailNotSentException failure = null;
        for (var notification : notifications) {
            if (notification.recipient() == null) {
                continue;
            }
            try {
                sender.send(notification, transfer);
            } catch (EmailNotSentException e) {
                log.warn(e.getMessage());
                failure = e;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

}
