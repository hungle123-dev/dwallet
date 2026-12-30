package com.dwallet.user.infrastructure.adapter.messaging;

import com.dwallet.common.event.outbox.Outbox;
import com.dwallet.user.application.domain.model.KycRejectReason;
import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.port.UserEventPort;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@AllArgsConstructor
public class UserEventPublisher implements UserEventPort {

    public static final String TOPIC = "user.events.v1";

    private final Outbox outbox;

    @Override
    public void userRegistered(UUID userId) {
        outbox.add(TOPIC, "User", userId, "UserRegistered", new UserRegistered(userId));
    }

    @Override
    public void kycVerified(User user) {
        kycStatusChanged(user, null);
    }

    @Override
    public void kycRejected(User user, KycRejectReason reason) {
        kycStatusChanged(user, reason);
    }

    //chỉ duyệt hồ sơ đang chờ, nên trạng thái cũ luôn là PENDING
    private void kycStatusChanged(User user, KycRejectReason reason) {
        outbox.add(TOPIC, "User", user.getId(), "KycStatusChanged", new KycStatusChanged(
                user.getId(), user.getEmail(), KycStatus.PENDING, user.getKycStatus(), reason));
    }

    private record KycStatusChanged(
            UUID userId, String email, KycStatus oldStatus, KycStatus newStatus, KycRejectReason reason) {
    }

    private record UserRegistered(UUID userId) {
    }

}
