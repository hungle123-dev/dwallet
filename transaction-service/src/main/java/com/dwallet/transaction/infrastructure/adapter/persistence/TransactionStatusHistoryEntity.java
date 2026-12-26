package com.dwallet.transaction.infrastructure.adapter.persistence;

import com.dwallet.transaction.application.domain.model.TransactionStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;
import java.time.Instant;
import java.util.UUID;
import static org.hibernate.annotations.UuidGenerator.Style.VERSION_7;

@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "transaction_status_history")
public class TransactionStatusHistoryEntity {

    @Id
    @UuidGenerator(style = VERSION_7)
    private UUID id;

    private UUID transactionId;

    @Enumerated(EnumType.STRING)
    private TransactionStatus fromStatus;

    @Enumerated(EnumType.STRING)
    private TransactionStatus toStatus;

    private String reason;

    private Instant createdAt;

}
