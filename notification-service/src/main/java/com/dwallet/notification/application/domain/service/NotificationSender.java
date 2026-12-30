package com.dwallet.notification.application.domain.service;

import com.dwallet.notification.application.domain.model.EmailContent;
import com.dwallet.notification.application.domain.model.Notification;
import com.dwallet.notification.application.exception.EmailNotSentException;
import com.dwallet.notification.application.port.EmailPort;
import com.dwallet.notification.application.port.NotificationRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
@AllArgsConstructor
public class NotificationSender {

    private final NotificationRepositoryPort repositoryPort;

    private final EmailPort emailPort;

    private final Clock clock;

    /**
     * Mỗi email một transaction: dòng của email bị giữ tới khi gửi xong, nên instance khác phải chờ rồi thấy đã gửi.
     * Vẫn có thể gửi hai lần nếu máy chủ email đã nhận mà ta không kịp biết (hết giờ chờ) hoặc không kịp ghi nhận
     * (service hay database chết); SMTP không cho tránh.
     */
    @Transactional(noRollbackFor = EmailNotSentException.class)
    public void send(Notification notification, EmailContent content) {
        if (repositoryPort.startAttempt(notification)) {
            emailPort.send(notification, content);
            repositoryPort.markSent(notification, clock.instant());
        }
    }

}
