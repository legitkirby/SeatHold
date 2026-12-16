CREATE TABLE IF NOT EXISTS t_order (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_no     VARCHAR(40) NOT NULL UNIQUE,
  user_id      BIGINT NOT NULL,
  event_id     BIGINT NOT NULL,
  total        DECIMAL(12,2) NOT NULL,
  status       VARCHAR(20) NOT NULL,
  deadline     TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS t_order_item (
  id        BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id  BIGINT NOT NULL,
  seat_id   BIGINT NOT NULL,
  price     DECIMAL(10,2) NOT NULL
);

CREATE TABLE IF NOT EXISTS t_ticket (
  id        BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id  BIGINT NOT NULL,
  seat_id   BIGINT NOT NULL,
  code      VARCHAR(40) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS t_waitlist (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  event_id BIGINT NOT NULL,
  seat_id BIGINT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'WAITING',
  offer_expires_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_waitlist_user_seat (user_id, seat_id),
  INDEX idx_waitlist_fifo (seat_id, status, id)
);
