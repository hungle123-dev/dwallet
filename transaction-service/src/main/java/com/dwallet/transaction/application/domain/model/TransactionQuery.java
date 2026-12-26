package com.dwallet.transaction.application.domain.model;

import java.time.Instant;
import java.util.Set;

/**
 * @param from   lấy giao dịch tạo từ thời điểm này
 * @param to     tới trước thời điểm này
 * @param before chỉ lấy giao dịch đứng sau vị trí này, tức là cũ hơn
 */
public record TransactionQuery(Set<TransactionType> types, Set<TransactionStatus> statuses,
                               Instant from, Instant to, TransactionPosition before, int limit) {

}
