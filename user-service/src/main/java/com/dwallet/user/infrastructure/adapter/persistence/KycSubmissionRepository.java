package com.dwallet.user.infrastructure.adapter.persistence;

import com.dwallet.user.application.domain.model.KycStatus;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface KycSubmissionRepository extends JpaRepository<KycSubmissionEntity, UUID> {

    @Query("""
            select s.id from KycSubmissionEntity s
            where s.status = PENDING and s.createdAt <= :time
            order by s.createdAt
            """)
    List<UUID> findPendingBefore(Instant time, Limit limit);

    //hồ sơ instance khác đang duyệt thì bỏ qua, không chờ
    @Query(nativeQuery = true, value = """
            SELECT * FROM kyc_submissions WHERE id = :id AND status = 'PENDING' FOR UPDATE SKIP LOCKED
            """)
    Optional<KycSubmissionEntity> lockPending(UUID id);

    boolean existsByIdNumberHashAndStatus(String idNumberHash, KycStatus status);

    boolean existsByUserIdAndStatusAndFaceHash(UUID userId, KycStatus status, String faceHash);

}
