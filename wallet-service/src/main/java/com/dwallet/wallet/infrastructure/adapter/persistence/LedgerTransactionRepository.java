package com.dwallet.wallet.infrastructure.adapter.persistence;

import com.dwallet.wallet.application.domain.model.PostingType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LedgerTransactionRepository extends JpaRepository<LedgerTransactionEntity, UUID> {

    Optional<LedgerTransactionEntity> findByReferenceIdAndPostingType(UUID referenceId, PostingType postingType);

    @Query("""
            select new com.dwallet.wallet.infrastructure.adapter.persistence.StatementRow(
                e.id, e.accountSeq, t.referenceId, t.postingType, e.direction, e.amount, e.balanceAfter,
                t.currency, t.description, t.createdAt)
            from LedgerTransactionEntity t join t.entries e
            where e.accountId = :accountId and e.accountSeq < :beforeSeq
                and t.createdAt >= :from and t.createdAt < :to
            order by e.accountSeq desc
            """)
    List<StatementRow> findStatement(UUID accountId, Instant from, Instant to, long beforeSeq, Limit limit);

}
