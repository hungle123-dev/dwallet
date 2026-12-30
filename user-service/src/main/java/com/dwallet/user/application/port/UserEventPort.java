package com.dwallet.user.application.port;

import com.dwallet.user.application.domain.model.KycRejectReason;
import com.dwallet.user.application.domain.model.User;

import java.util.UUID;

public interface UserEventPort {

    //gửi đi sau khi transaction hiện tại commit
    void userRegistered(UUID userId);

    void kycVerified(User user);

    void kycRejected(User user, KycRejectReason reason);

}
