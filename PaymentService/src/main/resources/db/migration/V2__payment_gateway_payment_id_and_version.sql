-- Two new columns on the payment table.
-- gateway_payment_id: the gateway's id of the payment itself (pay_...). We learn it once someone pays. A refund needs it.
-- version: a counter that goes up by one on every update. It stops two updates from overwriting each other.
ALTER TABLE payment
    ADD COLUMN gateway_payment_id VARCHAR(100) NULL,
    ADD COLUMN version            BIGINT       NOT NULL DEFAULT 0;