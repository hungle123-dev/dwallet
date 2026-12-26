package com.dwallet.transaction.application.domain.model;

import java.util.List;

public record TransactionDetail(Transaction transaction, List<StatusChange> history) {

}
