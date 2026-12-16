-- ---------------------------------------------------------------------------
-- Runs once, the first time the MySQL data volume is initialised.
-- One database per microservice (each service owns its own schema).
-- ---------------------------------------------------------------------------
CREATE DATABASE IF NOT EXISTS seathold_user    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS seathold_event   CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS seathold_order   CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS seathold_payment CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'seathold'@'%' IDENTIFIED BY 'seathold';

GRANT ALL PRIVILEGES ON seathold_user.*    TO 'seathold'@'%';
GRANT ALL PRIVILEGES ON seathold_event.*   TO 'seathold'@'%';
GRANT ALL PRIVILEGES ON seathold_order.*   TO 'seathold'@'%';
GRANT ALL PRIVILEGES ON seathold_payment.* TO 'seathold'@'%';

FLUSH PRIVILEGES;
