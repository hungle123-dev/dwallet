package com.dwallet.notification.application.domain.model;

import lombok.Builder;
import lombok.ToString;
import lombok.Value;

import java.time.Instant;
import java.util.UUID;

/**
 * Một lần chuyển tiền đã kết thúc, theo những gì event cho biết. Tên hai bên là tên đã che.
 */
@Value
@Builder
public class Transfer implements EmailContent {

    UUID transactionId;

    String senderName;

    //trống nếu giao dịch được tạo trước khi hệ thống lưu email
    @ToString.Exclude
    String senderEmail;

    String recipientName;

    @ToString.Exclude
    String recipientEmail;

    long amount;

    //trống nếu thất bại
    Instant completedAt;

    //trống nếu thành công
    String failureCode;

}
