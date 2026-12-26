package com.dwallet.common.time;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

//ngày người dùng chọn là ngày theo giờ Việt Nam
public final class VietnamDays {

    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    //ngày quá xa thì database không lưu được, nên kéo về trong khoảng
    private static final LocalDate FIRST_DAY = LocalDate.of(2000, 1, 1);

    private static final LocalDate LAST_DAY = LocalDate.of(9999, 1, 1);

    private VietnamDays() {
    }

    //trống nghĩa là từ đầu
    public static Instant startOf(LocalDate from) {
        return atStartOfDay(from == null ? FIRST_DAY : from);
    }

    //hết ngày to, trống nghĩa là tới cuối
    public static Instant endOf(LocalDate to) {
        return atStartOfDay(to == null || to.isAfter(LAST_DAY) ? LAST_DAY : to.plusDays(1));
    }

    private static Instant atStartOfDay(LocalDate day) {
        var date = day.isBefore(FIRST_DAY) ? FIRST_DAY : day.isAfter(LAST_DAY) ? LAST_DAY : day;
        return date.atStartOfDay(ZONE).toInstant();
    }

}
