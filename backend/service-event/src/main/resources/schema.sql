CREATE TABLE IF NOT EXISTS t_event (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(100) NOT NULL,
  venue       VARCHAR(100) NOT NULL,
  city        VARCHAR(60),
  category    VARCHAR(40),
  description VARCHAR(1000),
  image_url   VARCHAR(300),
  start_time  TIMESTAMP    NOT NULL,
  status      VARCHAR(20)  NOT NULL,
  price       DECIMAL(10,2) NOT NULL,
  rows_count  INT NOT NULL,
  cols_count  INT NOT NULL,
  INDEX idx_event_category (category)
);

CREATE TABLE IF NOT EXISTS t_seat (
  id        BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_id  BIGINT NOT NULL,
  row_no    INT NOT NULL,
  col_no    INT NOT NULL,
  price     DECIMAL(10,2) NOT NULL,
  status    VARCHAR(20) NOT NULL,
  hold_ref  VARCHAR(64),
  CONSTRAINT uk_seat UNIQUE (event_id, row_no, col_no),
  INDEX idx_seat_event (event_id)
);

CREATE TABLE IF NOT EXISTS t_event_review (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  rating TINYINT NOT NULL,
  comment VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_review_user_event (user_id, event_id),
  INDEX idx_review_event_created (event_id, created_at)
);
