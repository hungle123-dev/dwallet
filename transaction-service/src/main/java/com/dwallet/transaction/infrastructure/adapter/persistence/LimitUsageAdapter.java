package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.application.port.LimitUsagePort;
import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

//hai câu lệnh trên một bảng đếm, không cần entity
@Component
@AllArgsConstructor
public class LimitUsageAdapter implements LimitUsagePort {

    private final JdbcClient jdbcClient;

    //một câu lệnh vừa kiểm vừa cộng, nên hai request cùng lúc phải xếp hàng trên dòng đó
    @Override
    public boolean reserve(UUID userId, LocalDate date, long amount, long dailyLimit) {
        return jdbcClient.sql("""
                        INSERT INTO limit_usage AS usage (user_id, usage_date, used_amount)
                        VALUES (:userId, :date, :amount)
                        ON CONFLICT (user_id, usage_date) DO UPDATE
                        SET used_amount = usage.used_amount + :amount
                        WHERE usage.used_amount + :amount <= :dailyLimit
                        """)
                .param("userId", userId)
                .param("date", date)
                .param("amount", amount)
                .param("dailyLimit", dailyLimit)
                .update() == 1;
    }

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
    }

}
