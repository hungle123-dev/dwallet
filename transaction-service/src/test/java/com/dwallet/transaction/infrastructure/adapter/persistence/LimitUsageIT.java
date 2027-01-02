package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.AbstractIT;
import com.dwallet.transaction.application.port.LimitUsagePort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LimitUsageIT extends AbstractIT {

    private static final LocalDate JANUARY = LocalDate.of(2026, 1, 31);

    private static final LocalDate FEBRUARY = LocalDate.of(2026, 2, 1);

    @Autowired
    private LimitUsagePort port;

    private final UUID userId = UUID.randomUUID();

    @Test
    void shouldCountDaysOfMonthTogetherAndStartAgainNextMonth() {
        assertTrue(port.reserveMonth(userId, JANUARY, 60, 100));
        assertTrue(port.reserveMonth(userId, JANUARY.minusDays(30), 40, 100));
        assertFalse(port.reserveMonth(userId, JANUARY, 1, 100));

        assertTrue(port.reserveMonth(userId, FEBRUARY, 100, 100));
    }

    @Test
    void shouldReleaseDayAndMonthOfTheTransferOnly() {
        for (var date : new LocalDate[]{JANUARY, FEBRUARY}) {
            port.reserveDay(userId, date, 50, 100);
            port.reserveMonth(userId, date, 50, 100);
        }

        port.release(userId, JANUARY, 50);

        //the released day and month are empty again
        assertTrue(port.reserveDay(userId, JANUARY, 100, 100));
        assertTrue(port.reserveMonth(userId, JANUARY, 100, 100));
        //the others still hold exactly 50
        assertFalse(port.reserveDay(userId, FEBRUARY, 51, 100));
        assertTrue(port.reserveDay(userId, FEBRUARY, 50, 100));
        assertFalse(port.reserveMonth(userId, FEBRUARY, 51, 100));
        assertTrue(port.reserveMonth(userId, FEBRUARY, 50, 100));
    }

    //hai ngày khác nhau thì không xếp hàng ở bảng ngày, nên câu lệnh tháng phải tự giữ được hạn mức
    @Test
    void shouldNotPassMonthlyLimitWhenDifferentDaysRunAtOnce() throws Exception {
        var barrier = new CyclicBarrier(8);
        var reserved = 0;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<Boolean>>();
            for (int i = 0; i < 8; i++) {
                var date = JANUARY.minusDays(i);
                futures.add(executor.submit(() -> {
                    barrier.await();
                    return port.reserveMonth(userId, date, 30, 100);
                }));
            }
            for (var future : futures) {
                reserved += future.get() ? 1 : 0;
            }
        }

        assertEquals(3, reserved);
    }

}
