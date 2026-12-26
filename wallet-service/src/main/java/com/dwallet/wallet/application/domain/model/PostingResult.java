package com.dwallet.wallet.application.domain.model;

/**
 * @param created {@code false} khi lệnh này đã được ghi từ trước và chỉ trả lại kết quả cũ
 */
public record PostingResult(LedgerTransaction transaction, boolean created) {
}
