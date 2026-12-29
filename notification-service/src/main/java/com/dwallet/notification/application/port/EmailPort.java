package com.dwallet.notification.application.port;

import com.dwallet.notification.application.domain.model.Notification;
import com.dwallet.notification.application.domain.model.Transfer;

public interface EmailPort {

    /**
     * @throws com.dwallet.notification.application.exception.EmailNotSentException nếu máy chủ email không nhận
     */
    void send(Notification notification, Transfer transfer);

}
