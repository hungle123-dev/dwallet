package com.dwallet.notification.application.port;

import com.dwallet.notification.application.domain.model.EmailContent;
import com.dwallet.notification.application.domain.model.Notification;

public interface EmailPort {

    /**
     * @throws com.dwallet.notification.application.exception.EmailNotSentException nếu máy chủ email không nhận
     */
    void send(Notification notification, EmailContent content);

}
