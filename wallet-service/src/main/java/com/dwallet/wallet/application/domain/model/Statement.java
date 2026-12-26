package com.dwallet.wallet.application.domain.model;

import java.util.List;

/**
 * @param nextSeq dùng làm {@code beforeSeq} của trang sau, trống nếu đã hết
 */
public record Statement(List<StatementLine> lines, Long nextSeq) {

}
