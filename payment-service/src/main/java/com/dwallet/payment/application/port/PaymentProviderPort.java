package com.dwallet.payment.application.port;

import com.dwallet.payment.application.domain.model.CheckoutSession;
import com.dwallet.payment.application.domain.model.Payment;
import com.dwallet.payment.application.domain.model.PaymentResult;
import com.dwallet.payment.application.exception.ProviderUnavailableException;

import java.util.Optional;

//cổng thanh toán
public interface PaymentProviderPort {

    /**
     * Gọi lại với cùng khoản thu thì nhận lại đúng phiên cũ.
     *
     * @throws ProviderUnavailableException nếu chưa biết phiên đã mở hay chưa
     */
    CheckoutSession openCheckout(Payment payment);

    /**
     * @return trống nếu cổng chưa có kết quả
     * @throws ProviderUnavailableException nếu cổng không trả lời được
     */
    Optional<PaymentResult> findResult(Payment payment);

}
