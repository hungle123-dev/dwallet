package com.dwallet.user.infrastructure.adapter.persistence;

import com.dwallet.common.crypto.AesGcmCipher;
import com.dwallet.user.application.domain.model.KycApplication;
import com.dwallet.user.application.domain.model.KycRejectReason;
import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.KycSubmission;
import com.dwallet.user.application.port.KycRepositoryPort;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@AllArgsConstructor
public class KycRepositoryAdapter implements KycRepositoryPort {

    private final KycSubmissionRepository repository;

    private final AesGcmCipher cipher;

    private final KeyedHash hash;

    @Override
    public void create(KycApplication application, Instant createdAt) {
        repository.save(KycSubmissionEntity.builder()
                .userId(application.userId())
                .fullName(application.fullName())
                .idNumberEncrypted(cipher.encrypt(application.idNumber()))
                .idNumberHash(hash.of(application.idNumber()))
                .faceHash(hash.of(application.faceSample()))
                .status(KycStatus.PENDING)
                .createdAt(createdAt)
                .build());
    }

    @Override
    public List<UUID> findPendingBefore(Instant time, int limit) {
        return repository.findPendingBefore(time, Limit.of(limit));
    }

    @Override
    public Optional<KycSubmission> lockPending(UUID id) {
        return repository.lockPending(id).map(entity -> new KycSubmission(
                entity.getId(), entity.getUserId(), entity.getFullName(),
                cipher.decrypt(entity.getIdNumberEncrypted())));
    }

    @Override
    public boolean isIdNumberVerified(String idNumber) {
        return repository.existsByIdNumberHashAndStatus(hash.of(idNumber), KycStatus.VERIFIED);
    }

    @Override
    public boolean isVerifiedFace(UUID userId, String faceSample) {
        return repository.existsByUserIdAndStatusAndFaceHash(userId, KycStatus.VERIFIED, hash.of(faceSample));
    }

    @Override
    public void verify(UUID id, Instant reviewedAt) {
        finish(id, KycStatus.VERIFIED, null, reviewedAt);
    }

    @Override
    public void reject(UUID id, KycRejectReason reason, Instant reviewedAt) {
        finish(id, KycStatus.REJECTED, reason, reviewedAt);
    }

    private void finish(UUID id, KycStatus status, KycRejectReason reason, Instant reviewedAt) {
        var entity = repository.findById(id).orElseThrow();
        entity.setStatus(status);
        entity.setRejectReason(reason);
        entity.setReviewedAt(reviewedAt);
        repository.save(entity);
    }

}
