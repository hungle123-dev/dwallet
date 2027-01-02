package com.dwallet.transaction.application.port;

import java.time.LocalDate;
import java.util.UUID;

public interface LimitUsagePort {

    /**
     * Cộng vào số đã dùng trong ngày nếu tổng không vượt hạn mức. Các request cùng lúc không vượt được.
     *
     * @return {@code false} nếu không đủ hạn mức, khi đó không ghi gì
     */
    boolean reserveDay(UUID userId, LocalDate date, long amount, long limit);

    /**
     * Như trên, cho tháng của ngày này.
     */
    boolean reserveMonth(UUID userId, LocalDate date, long amount, long limit);

    //trả lại cho cả ngày và tháng
    void release(UUID userId, LocalDate date, long amount);

}
