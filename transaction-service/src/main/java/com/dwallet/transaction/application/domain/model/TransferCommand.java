package com.dwallet.transaction.application.domain.model;

import lombok.Builder;
import lombok.ToString;
import lombok.Value;
import java.util.UUID;

@Value
@Builder
public class TransferCommand {

    UUID userId;

    String idempotencyKey;

    String recipientPhone;

    long amount;

    Currency currency;

    String description;

    //không bao giờ được in ra
    @ToString.Exclude
    String pin;

    //trống nếu không kèm xác thực khuôn mặt
    @ToString.Exclude
    String faceCheckToken;

}
