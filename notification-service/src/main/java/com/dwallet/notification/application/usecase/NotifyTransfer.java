package com.dwallet.notification.application.usecase;

import com.dwallet.notification.application.domain.model.Transfer;

import java.util.UUID;

public interface NotifyTransfer {

    //gọi lại với cùng event thì chỉ gửi những email chưa gửi được
    void transferCompleted(UUID eventId, Transfer transfer);

    void transferFailed(UUID eventId, Transfer transfer);

    //đã thử lại hết số lần
    void giveUp(UUID eventId);

}
