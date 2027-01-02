-- Which gateway has this payment: RAZORPAY or STRIPE. The job needs it, to know whom to ask.
-- Every payment made before this column existed went to Razorpay.
ALTER TABLE payment ADD COLUMN gateway VARCHAR(20) NOT NULL DEFAULT 'RAZORPAY';

-- Webhooks (Phase C) will look payments up by gateway + the gateway's id. An index makes that fast.
CREATE INDEX idx_payment_gateway_reference ON payment (gateway, gateway_reference);

-- A real Stripe checkout address is about 400 characters long (a Razorpay one about 30). 500 is too tight.
ALTER TABLE payment MODIFY payment_url VARCHAR(2000);