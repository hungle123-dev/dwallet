package com.dwallet.transaction.application.domain.model;

/**
 * Kết quả gửi lệnh ghi sổ sang wallet-service.
 *
 * @param code lý do, chỉ có khi bị từ chối
 */
public record PostingOutcome(Result result, String code) {

    public enum Result {

        POSTED,

        //sổ cái chắc chắn không ghi gì
        REJECTED,

        //không biết đã ghi hay chưa
        UNKNOWN,

        //chưa gửi đi: circuit breaker đang chặn
        NOT_SENT

    }

    public static PostingOutcome posted() {
        return new PostingOutcome(Result.POSTED, null);
    }

    public static PostingOutcome rejected(String code) {
        return new PostingOutcome(Result.REJECTED, code);
    }

    public static PostingOutcome notSent() {
        return new PostingOutcome(Result.NOT_SENT, null);
    }

    public static PostingOutcome unknown() {
        return new PostingOutcome(Result.UNKNOWN, null);
    }

}
