-- Account/IP access control and automatic room blocking after the configured threshold.
-- Run once on vocaclass_db after 11_exam_supervision.sql.

-- Existing rooms inherited WARN by default. The current requested behavior is to block
-- from the first violation beyond the room limit (for example 4/3). Owners can still
-- choose another policy for future rooms or edit an open room before an exam starts.
ALTER TABLE rooms
  MODIFY COLUMN violation_action ENUM('WARN', 'AUTO_SUBMIT', 'BLOCK') NOT NULL DEFAULT 'BLOCK';

UPDATE rooms SET violation_action='BLOCK' WHERE violation_action='WARN';

CREATE TABLE IF NOT EXISTS account_access_blocks (
  user_id BIGINT UNSIGNED NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  reason VARCHAR(500) NOT NULL,
  blocked_by VARCHAR(64) NOT NULL,
  blocked_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  unblocked_by VARCHAR(64) NULL,
  unblocked_at DATETIME(3) NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (user_id),
  KEY idx_account_access_blocks_active (is_active, blocked_at),
  CONSTRAINT fk_account_access_blocks_user FOREIGN KEY (user_id)
    REFERENCES users (user_id) ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS server_ip_blocks (
  ip_address VARCHAR(45) NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  reason VARCHAR(500) NOT NULL,
  blocked_by VARCHAR(64) NOT NULL,
  blocked_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  unblocked_by VARCHAR(64) NULL,
  unblocked_at DATETIME(3) NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (ip_address),
  KEY idx_server_ip_blocks_active (is_active, blocked_at)
) ENGINE=InnoDB;
