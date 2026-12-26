package com.dwallet.wallet.application.domain.model;

import java.time.Instant;

/**
 * @param from      lấy bút toán ghi từ thời điểm này
 * @param to        tới trước thời điểm này
 * @param beforeSeq chỉ lấy bút toán có số thứ tự nhỏ hơn số này
 */
public record StatementQuery(Instant from, Instant to, long beforeSeq, int limit) {

}
