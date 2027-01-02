package com.dwallet.user.application.port;

import com.dwallet.user.application.domain.model.KycApplication;
import com.dwallet.user.application.domain.model.KycRejectReason;
import com.dwallet.user.application.domain.model.KycSubmission;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KycRepositoryPort {

    void create(KycApplication application, Instant createdAt);

    //cũ nhất trước
    List<UUID> findPendingBefore(Instant time, int limit);

    /**
     * Khóa hồ sơ cho tới khi transaction kết thúc.
     *
     * @return trống nếu hồ sơ không còn chờ duyệt hoặc đang bị khóa
     */
    Optional<KycSubmission> lockPending(UUID id);

    boolean isIdNumberVerified(String idNumber);

    void verify(UUID id, Instant reviewedAt);

    void reject(UUID id, KycRejectReason reason, Instant reviewedAt);

}
