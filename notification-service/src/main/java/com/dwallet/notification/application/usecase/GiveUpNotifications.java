package com.dwallet.notification.application.usecase;

import java.util.UUID;

public interface GiveUpNotifications {

    //đã thử lại hết số lần
    void giveUp(UUID eventId);

}
