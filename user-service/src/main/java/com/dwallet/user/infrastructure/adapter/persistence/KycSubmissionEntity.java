package com.dwallet.user.infrastructure.adapter.persistence;

import com.dwallet.user.application.domain.model.KycRejectReason;
import com.dwallet.user.application.domain.model.KycStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

import static org.hibernate.annotations.UuidGenerator.Style.VERSION_7;

@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "kyc_submissions")
public class KycSubmissionEntity {

    @Id
    @UuidGenerator(style = VERSION_7)
    private UUID id;

    private UUID userId;

    private String fullName;

    @ToString.Exclude
    private byte[] idNumberEncrypted;

    @ToString.Exclude
    private String idNumberHash;

    @ToString.Exclude
    private String faceHash;

    @Enumerated(EnumType.STRING)
    private KycStatus status;

    @Enumerated(EnumType.STRING)
    private KycRejectReason rejectReason;

    private Instant createdAt;

    private Instant reviewedAt;

}
