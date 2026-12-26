package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.common.time.VietnamDays;
import com.dwallet.transaction.application.domain.model.TransactionPosition;
import com.dwallet.transaction.application.domain.model.TransactionQuery;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import com.dwallet.transaction.application.domain.model.TransactionType;
import com.dwallet.transaction.application.exception.InvalidTransactionQueryException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.EnumSet;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.US_ASCII;

//đổi tham số của API thành điều kiện đọc danh sách giao dịch
public final class TransactionQueryMapper {

    //trang đầu bắt đầu từ sau mọi giao dịch
    private static final TransactionPosition NEWEST =
            new TransactionPosition(VietnamDays.endOf(null), new UUID(-1, -1));

    private TransactionQueryMapper() {
    }

    //type, status trống nghĩa là không lọc
    public static TransactionQuery toQuery(String type, String status, LocalDate from, LocalDate to,
                                           int limit, String cursor) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidTransactionQueryException("from must not be after to");
        }
        return new TransactionQuery(
                type == null ? EnumSet.allOf(TransactionType.class) : EnumSet.of(TransactionType.valueOf(type)),
                status == null ? EnumSet.allOf(TransactionStatus.class)
                        : EnumSet.of(TransactionStatus.valueOf(status)),
                VietnamDays.startOf(from),
                VietnamDays.endOf(to),
                cursor == null ? NEWEST : decode(cursor),
                limit);
    }

    public static String encode(TransactionPosition position) {
        return position == null ? null : Base64.getUrlEncoder().withoutPadding()
                .encodeToString((position.createdAt() + "|" + position.id()).getBytes(US_ASCII));
    }

    private static TransactionPosition decode(String cursor) {
        try {
            var parts = new String(Base64.getUrlDecoder().decode(cursor), US_ASCII).split("\\|", 2);
            var createdAt = Instant.parse(parts[0]);
            //thời điểm ngoài khoảng này thì không phải cursor do API trả ra
            if (parts.length < 2 || createdAt.isAfter(NEWEST.createdAt()) || createdAt.isBefore(Instant.EPOCH)) {
                throw new InvalidTransactionQueryException("cursor is not valid");
            }
            return new TransactionPosition(createdAt, UUID.fromString(parts[1]));
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new InvalidTransactionQueryException("cursor is not valid");
        }
    }

}
