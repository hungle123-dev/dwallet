package com.dwallet.wallet.infrastructure.adapter.persistence;

import com.dwallet.wallet.application.domain.model.LedgerEntry;
import com.dwallet.wallet.application.domain.model.LedgerTransaction;
import com.dwallet.wallet.application.domain.model.PostingType;
import com.dwallet.wallet.application.domain.model.StatementLine;
import com.dwallet.wallet.application.domain.model.StatementQuery;
import com.dwallet.wallet.application.exception.IdempotencyKeyReusedException;
import com.dwallet.wallet.application.port.LedgerRepositoryPort;
import jakarta.persistence.EntityManager;
import lombok.AllArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

//@Repository để Spring đổi lỗi của EntityManager (ví dụ chờ khóa quá lâu) thành DataAccessException
@Repository
@AllArgsConstructor
public class LedgerRepositoryAdapter implements LedgerRepositoryPort {

    private static final String REFERENCE_CONSTRAINT = "uq_ledger_transactions_reference";

    private final EntityManager entityManager;

    private final LedgerTransactionRepository repository;

    @Override
    public Optional<LedgerTransaction> read(UUID referenceId, PostingType postingType) {
        return repository.findByReferenceIdAndPostingType(referenceId, postingType).map(this::toDomainObject);
    }

    @Override
    public List<StatementLine> readLines(UUID accountId, StatementQuery query) {
        return repository.findStatement(
                        accountId, query.from(), query.to(), query.beforeSeq(), Limit.of(query.limit()))
                .stream()
                .map(this::toDomainObject)
                .toList();
    }

    @Override
    public LedgerTransaction create(LedgerTransaction transaction) {
        var entity = toEntity(transaction);
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (ConstraintViolationException e) {
            //hai lệnh khác nhau dùng chung mã trên các ví khác nhau thì không chờ nhau ở bước khóa
            if (REFERENCE_CONSTRAINT.equals(e.getConstraintName())) {
                throw new IdempotencyKeyReusedException(transaction.getReferenceId());
            }
            throw e;
        }
        return toDomainObject(entity);
    }

    private LedgerTransaction toDomainObject(LedgerTransactionEntity entity) {
        return LedgerTransaction.builder()
                .id(entity.getId())
                .referenceId(entity.getReferenceId())
                .postingType(entity.getPostingType())
                .currency(entity.getCurrency())
                .amount(entity.getAmount())
                .fee(entity.getFee())
                .description(entity.getDescription())
                .createdAt(entity.getCreatedAt())
                .entries(entity.getEntries().stream().map(this::toDomainObject).toList())
                .build();
    }

    private LedgerEntry toDomainObject(LedgerEntryEntity entity) {
        return LedgerEntry.builder()
                .lineNo(entity.getLineNo())
                .accountId(entity.getAccountId())
                .accountSeq(entity.getAccountSeq())
                .direction(entity.getDirection())
                .amount(entity.getAmount())
                .balanceAfter(entity.getBalanceAfter())
                .build();
    }

    private StatementLine toDomainObject(StatementRow row) {
        return StatementLine.builder()
                .entryId(row.entryId())
                .accountSeq(row.accountSeq())
                .referenceId(row.referenceId())
                .postingType(row.postingType())
                .direction(row.direction())
                .amount(row.amount())
                .balanceAfter(row.balanceAfter())
                .currency(row.currency())
                .description(row.description())
                .createdAt(row.createdAt())
                .build();
    }

    private LedgerTransactionEntity toEntity(LedgerTransaction transaction) {
        return LedgerTransactionEntity.builder()
                .referenceId(transaction.getReferenceId())
                .postingType(transaction.getPostingType())
                .currency(transaction.getCurrency())
                .amount(transaction.getAmount())
                .fee(transaction.getFee())
                .description(transaction.getDescription())
                .createdAt(transaction.getCreatedAt())
                .entries(transaction.getEntries().stream().map(this::toEntity).toList())
                .build();
    }

    private LedgerEntryEntity toEntity(LedgerEntry entry) {
        return LedgerEntryEntity.builder()
                .lineNo(entry.getLineNo())
                .accountId(entry.getAccountId())
                .accountSeq(entry.getAccountSeq())
                .direction(entry.getDirection())
                .amount(entry.getAmount())
                .balanceAfter(entry.getBalanceAfter())
                .build();
    }

}
