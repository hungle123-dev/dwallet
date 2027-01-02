package com.dwallet.payment.application.domain.model;

/**
 * Phiên thanh toán ở cổng thanh toán.
 *
 * @param providerRef mã tra soát, có trong file đối soát
 * @param checkoutUrl trang để người dùng trả tiền
 */
public record CheckoutSession(String id, String providerRef, String checkoutUrl) {

    //thiếu một trong ba thì khoản thu kẹt ở PENDING: không có trang để trả tiền hoặc không nhận ra webhook
    public CheckoutSession {
        if (isBlank(id) || isBlank(providerRef) || isBlank(checkoutUrl)) {
            throw new IllegalArgumentException("Checkout session is missing a field");
        }
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

}
