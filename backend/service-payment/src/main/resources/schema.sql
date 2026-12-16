CREATE TABLE IF NOT EXISTS t_payment (
  id        BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id  BIGINT NOT NULL UNIQUE,
  user_id   BIGINT NOT NULL,
  amount    DECIMAL(12,2) NOT NULL,
  status    VARCHAR(20) NOT NULL
);

-- Payment intents. Kept separate from t_payment (used by the legacy /internal/payments endpoints)
-- so those contracts stay intact. No card/bank data is ever stored here. Card payments run through
-- Stripe in TEST mode (see payment.stripe in application.yml); the remaining methods are simulated.
CREATE TABLE IF NOT EXISTS t_payment_intent (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id         BIGINT,                       -- nullable: top-ups have no order
  user_id          BIGINT NOT NULL,
  amount           DECIMAL(12,2) NOT NULL,
  currency         VARCHAR(8) NOT NULL,
  purpose          VARCHAR(16) NOT NULL,         -- ORDER | TOPUP
  method           VARCHAR(20) NOT NULL,         -- card | applepay | googlepay | alipay | wechat | wallet
  provider         VARCHAR(32) NOT NULL,         -- sandbox | wallet | stripe
  provider_ref     VARCHAR(64),                  -- provider transaction reference
  status           VARCHAR(16) NOT NULL,         -- CREATED | PROCESSING | SUCCEEDED | FAILED | CANCELLED | EXPIRED
  mode             VARCHAR(16) NOT NULL,         -- SANDBOX | STRIPE
  sandbox_token    VARCHAR(64),                  -- sandbox confirmation token
  sandbox_payload  VARCHAR(255),                 -- sandbox confirmation payload (also the QR payload)
  client_secret    VARCHAR(255),                 -- live-PSP confirmation secret (Stripe Elements)
  created_at       TIMESTAMP NOT NULL,
  expires_at       TIMESTAMP NOT NULL,
  updated_at       TIMESTAMP NOT NULL,
  settled_at       TIMESTAMP
);