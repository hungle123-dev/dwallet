package com.dwallet.notification.application.domain.model;

/**
 * Những gì cần để viết nội dung email.
 */
public sealed interface EmailContent permits Transfer, KycResult {

}
