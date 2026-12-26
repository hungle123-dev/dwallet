CREATE TABLE outbox (
    id             UUID         PRIMARY KEY,
    seq            BIGINT       GENERATED ALWAYS AS IDENTITY,
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id   UUID         NOT NULL,
    topic          VARCHAR(100) NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    payload        JSONB        NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at   TIMESTAMPTZ
);

CREATE INDEX idx_outbox_unpublished ON outbox (seq) WHERE published_at IS NULL;

-- User có hồ sơ từ trước cũng phải được mở ví.
INSERT INTO outbox (id, aggregate_type, aggregate_id, topic, event_type, payload)
SELECT event_id, 'User', id, 'user.events.v1', 'UserRegistered',
       jsonb_build_object(
           'eventId', event_id,
           'eventType', 'UserRegistered',
           'eventVersion', 1,
           'occurredAt', to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
           'producer', 'user-service',
           'aggregateType', 'User',
           'aggregateId', id,
           'correlationId', id,
           'causationId', NULL,
           'payload', jsonb_build_object('userId', id))
FROM (SELECT gen_random_uuid() AS event_id, id FROM users) AS existing;
