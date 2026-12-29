package com.dwallet.notification.application.exception;

import com.dwallet.notification.application.domain.model.Notification;

//không kèm lỗi gốc: lỗi của SMTP thường có địa chỉ email, mà exception thì được ghi vào log và DLT
public class EmailNotSentException extends RuntimeException {

    public EmailNotSentException(Notification notification, Exception cause) {
        super("Could not send " + notification + ": " + cause.getClass().getSimpleName());
    }

}
