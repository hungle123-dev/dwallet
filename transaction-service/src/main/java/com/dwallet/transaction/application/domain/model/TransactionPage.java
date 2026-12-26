package com.dwallet.transaction.application.domain.model;

import java.util.List;

/**
 * @param next dùng làm {@code before} của trang sau, trống nếu đã hết
 */
public record TransactionPage(List<Transaction> items, TransactionPosition next) {

}
