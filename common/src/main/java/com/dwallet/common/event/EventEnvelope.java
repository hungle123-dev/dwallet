package com.dwallet.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Khung chung của mọi message (Event Catalog §2).
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        String producer,
        String aggregateType,
        UUID aggregateId,
        UUID correlationId,
        UUID causationId,
        T payload) {

}
