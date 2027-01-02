package com.dwallet.payment.application.usecase;

import com.dwallet.payment.application.domain.model.WebhookEvent;

public interface ReceiveWebhook {

    void receive(WebhookEvent event);

}
