CREATE TABLE users (
    id            UUID         PRIMARY KEY,
    email         VARCHAR(254) NOT NULL,
    phone_number  VARCHAR(15)  NOT NULL,
    full_name     VARCHAR(100),
    date_of_birth DATE,
    kyc_status    VARCHAR(10)  NOT NULL DEFAULT 'NONE',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT uq_users_phone_number UNIQUE (phone_number),
    CONSTRAINT chk_users_kyc_status CHECK (kyc_status IN ('NONE', 'PENDING', 'VERIFIED', 'REJECTED'))
);
