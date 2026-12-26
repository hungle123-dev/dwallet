package com.dwallet.transaction.application.domain.model;

import java.time.Instant;

//một dòng lịch sử; reason là mã lỗi khi giao dịch thất bại
public record StatusChange(TransactionStatus status, String reason, Instant at) {

}
