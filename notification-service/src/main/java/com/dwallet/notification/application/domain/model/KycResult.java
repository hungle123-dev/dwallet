package com.dwallet.notification.application.domain.model;

import java.time.Instant;

/**
 * @param reviewedAt   có trong email, vì email gửi lại có thể tới sau email của lần nộp tiếp theo
 * @param rejectReason trống nếu được duyệt
 */
public record KycResult(Instant reviewedAt, String rejectReason) implements EmailContent {

}
