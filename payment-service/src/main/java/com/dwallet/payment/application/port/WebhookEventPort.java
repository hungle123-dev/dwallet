package com.dwallet.payment.application.port;

import com.dwallet.payment.application.domain.model.WebhookEvent;

public interface WebhookEventPort {

    /**
     * @return {@code false} nếu webhook này đã được lưu rồi
     */
    boolean saveIfAbsent(WebhookEvent event);

}
