package com.dwallet.transaction.application.domain.model;

import java.time.Instant;
import java.util.UUID;

//vị trí của một giao dịch trong danh sách: theo thời điểm tạo, trùng thì theo id
public record TransactionPosition(Instant createdAt, UUID id) {

}
