package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.common.time.VietnamDays;
import com.dwallet.wallet.application.domain.model.StatementQuery;
import com.dwallet.wallet.application.exception.InvalidStatementQueryException;

import java.time.LocalDate;
import java.util.Base64;

import static java.nio.charset.StandardCharsets.US_ASCII;

//đổi tham số của API thành điều kiện đọc sao kê
public final class StatementQueryMapper {

    private StatementQueryMapper() {
    }

    public static StatementQuery toQuery(LocalDate from, LocalDate to, int limit, String cursor) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidStatementQueryException("from must not be after to");
        }
        return new StatementQuery(
                VietnamDays.startOf(from),
                VietnamDays.endOf(to),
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

}
