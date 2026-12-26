package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.application.domain.model.StatementQuery;
import com.dwallet.wallet.application.exception.InvalidStatementQueryException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;

import static java.nio.charset.StandardCharsets.US_ASCII;

//đổi tham số của API thành điều kiện đọc sao kê
public final class StatementQueryMapper {

    //ngày người dùng chọn là ngày theo giờ Việt Nam
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final LocalDate FIRST_DAY = LocalDate.of(2000, 1, 1);

    private static final LocalDate LAST_DAY = LocalDate.of(9999, 1, 1);

    private StatementQueryMapper() {
    }

    public static StatementQuery toQuery(LocalDate from, LocalDate to, int limit, String cursor) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidStatementQueryException("from must not be after to");
        }
        return new StatementQuery(
                startOfDay(from == null ? FIRST_DAY : from),
                startOfDay(to == null || to.isAfter(LAST_DAY) ? LAST_DAY : to.plusDays(1)),
                cursor == null ? Long.MAX_VALUE : decode(cursor),
                limit);
    }

    public static String encode(Long seq) {
        return seq == null ? null : Base64.getUrlEncoder().withoutPadding()
                .encodeToString(Long.toString(seq).getBytes(US_ASCII));
    }

    private static long decode(String cursor) {
        try {
            return Long.parseLong(new String(Base64.getUrlDecoder().decode(cursor), US_ASCII));
        } catch (IllegalArgumentException e) {
            throw new InvalidStatementQueryException("cursor is not valid");
        }
    }

    private static Instant startOfDay(LocalDate day) {
        //ngày quá xa thì database không lưu được, nên kéo về trong khoảng
        var date = day.isBefore(FIRST_DAY) ? FIRST_DAY : day.isAfter(LAST_DAY) ? LAST_DAY : day;
        return date.atStartOfDay(ZONE).toInstant();
    }

}
