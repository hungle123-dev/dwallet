package com.dwallet.wallet.infrastructure.adapter.persistence;

import com.dwallet.wallet.application.domain.model.Currency;
import com.dwallet.wallet.application.domain.model.Direction;
import com.dwallet.wallet.application.domain.model.PostingType;

import java.time.Instant;
import java.util.UUID;

//một bút toán kèm thông tin của lệnh ghi ra nó
public record StatementRow(UUID entryId, long accountSeq, UUID referenceId, PostingType postingType,
                           Direction direction, long amount, long balanceAfter, Currency currency,
                           String description, Instant createdAt) {

}
