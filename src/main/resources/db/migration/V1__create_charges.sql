CREATE TABLE charges (
    id               UUID          PRIMARY KEY,
    txid             VARCHAR(35)   NOT NULL UNIQUE,
    amount           NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    description      VARCHAR(72),
    status           VARCHAR(16)   NOT NULL CHECK (status IN ('PENDING', 'PAID', 'EXPIRED', 'CANCELLED')),
    pix_copy_paste   TEXT          NOT NULL,
    idempotency_key  VARCHAR(64)   NOT NULL UNIQUE,
    request_hash     VARCHAR(64)   NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL,
    expires_at       TIMESTAMPTZ   NOT NULL,
    paid_at          TIMESTAMPTZ,
    version          BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT paid_at_only_when_paid CHECK ((status = 'PAID') = (paid_at IS NOT NULL))
);

-- O job de expiração procura só pendentes vencidas: índice parcial, pequeno e direto.
CREATE INDEX idx_charges_pending_expires_at ON charges (expires_at) WHERE status = 'PENDING';
