package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.AbstractIT;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MonthlyLimitMigrationIT extends AbstractIT {

    private static final String SCHEMA = "before_monthly_limit";

    @Autowired
    private DataSource dataSource;

    @Test
    void shouldCountWhatWasUsedBeforeMonthlyLimitExisted() {
        //given usage saved by the previous version
        migrateTo("5");
        var userId = UUID.randomUUID();
        for (var usage : List.of("'2026-01-30', 10", "'2026-01-31', 20", "'2026-02-01', 40")) {
            jdbcTemplate.update("INSERT INTO " + SCHEMA + ".limit_usage VALUES (?, " + usage + ")", userId);
        }

        migrateTo("6");

        assertEquals(List.of("2026-01-01 30", "2026-02-01 40"), jdbcTemplate.queryForList(
                "SELECT usage_month || ' ' || used_amount FROM " + SCHEMA + ".monthly_limit_usage "
                        + "WHERE user_id = ? ORDER BY usage_month", String.class, userId));
    }

    private void migrateTo(String version) {
        Flyway.configure().dataSource(dataSource).schemas(SCHEMA).target(version).load().migrate();
    }

}
