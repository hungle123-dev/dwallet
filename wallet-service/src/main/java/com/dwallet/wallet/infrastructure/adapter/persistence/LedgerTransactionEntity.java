package com.dwallet.wallet.infrastructure.adapter.persistence;

import com.dwallet.wallet.application.domain.model.Currency;
import com.dwallet.wallet.application.domain.model.PostingType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hibernate.annotations.UuidGenerator.Style.VERSION_7;

@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "ledger_transactions")
public class LedgerTransactionEntity {

    @Id
    @UuidGenerator(style = VERSION_7)
    private UUID id;

    private UUID referenceId;

    @Enumerated(EnumType.STRING)
    private PostingType postingType;

    @Enumerated(EnumType.STRING)
    private Currency currency;

    private long amount;

    private long fee;

    private String description;

    private Instant createdAt;

    @OneToMany(cascade = CascadeType.PERSIST)
    @JoinColumn(name = "transaction_id", nullable = false, updatable = false)
    @OrderBy("lineNo")
    private List<LedgerEntryEntity> entries;

}
