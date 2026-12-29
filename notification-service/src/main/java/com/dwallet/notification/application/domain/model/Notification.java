package com.dwallet.notification.application.domain.model;

import java.util.UUID;

/**
 * Một email cần gửi. Cùng event, cùng người nhận và cùng mẫu thì chỉ gửi một lần.
 */
public record Notification(UUID eventId, String recipient, Template template) {

    //không in địa chỉ email
    @Override
    public String toString() {
        return template + " of event " + eventId;
    }

}
