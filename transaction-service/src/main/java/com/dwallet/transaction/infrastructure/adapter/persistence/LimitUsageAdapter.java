package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.application.port.LimitUsagePort;
import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.OptionalLong;
import java.util.UUID;

//vài câu lệnh trên hai bảng đếm, không cần entity
@Component
@AllArgsConstructor
public class LimitUsageAdapter implements LimitUsagePort {

    private final JdbcClient jdbcClient;

    //một câu lệnh vừa kiểm vừa cộng, nên hai request cùng lúc phải xếp hàng trên dòng đó
    @Override
    public OptionalLong reserveDay(UUID userId, LocalDate date, long amount, long limit) {
        return reserve("""
                INSERT INTO limit_usage AS usage (user_id, usage_date, used_amount)
                VALUES (:userId, :date, :amount)
                ON CONFLICT (user_id, usage_date) DO UPDATE
                SET used_amount = usage.used_amount + :amount
                WHERE usage.used_amount + :amount <= :limit
                RETURNING used_amount
                """, userId, date, amount, limit);
    }

    @Override
    public OptionalLong reserveMonth(UUID userId, LocalDate date, long amount, long limit) {
        return reserve("""
                INSERT INTO monthly_limit_usage AS usage (user_id, usage_month, used_amount)
                VALUES (:userId, :date, :amount)
                ON CONFLICT (user_id, usage_month) DO UPDATE
                SET used_amount = usage.used_amount + :amount
                WHERE usage.used_amount + :amount <= :limit
                RETURNING used_amount
                """, userId, firstDayOfMonth(date), amount, limit);
    }

    //cùng thứ tự với lúc trừ: ngày trước, tháng sau, để không khóa chéo nhau
    @Override
    public void release(UUID userId, LocalDate date, long amount) {
        jdbcClient.sql("""
                        UPDATE limit_usage SET used_amount = used_amount - :amount
                        WHERE user_id = :userId AND usage_date = :date
                        """)
                .param("userId", userId)
                .param("date", date)
                .param("amount", amount)
                .update();
        jdbcClient.sql("""
                        UPDATE monthly_limit_usage SET used_amount = used_amount - :amount
                        WHERE user_id = :userId AND usage_month = :month
                        """)
                .param("userId", userId)
                .param("month", firstDayOfMonth(date))
                .param("amount", amount)
                .update();
    }

    private OptionalLong reserve(String sql, UUID userId, LocalDate date, long amount, long limit) {
        return jdbcClient.sql(sql)
                .param("userId", userId)
                .param("date", date)
                .param("amount", amount)
                .param("limit", limit)
                .query(Long.class)
                .optional()
                .map(OptionalLong::of)
                .orElseGet(OptionalLong::empty);
    }

    private LocalDate firstDayOfMonth(LocalDate date) {
        return date.withDayOfMonth(1);
    }

}
