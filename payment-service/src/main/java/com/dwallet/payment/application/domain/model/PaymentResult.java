package com.dwallet.payment.application.domain.model;

import java.time.Instant;

/**
 * Kết quả do cổng thanh toán báo, qua webhook hoặc khi được hỏi.
 *
 * @param amount        số tiền cổng đã thu
 * @param failureReason trống nếu thành công
 * @param completedAt   giờ cổng ghi nhận
 */
public record PaymentResult(boolean succeeded, long amount, Currency currency, String failureReason,
                            Instant completedAt) {

}
