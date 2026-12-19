-- Additive migration for exam supervision and room-scoped moderation.
-- Run once on vocaclass_db after the existing database migrations.

ALTER TABLE rooms
  ADD COLUMN max_violations SMALLINT UNSIGNED NOT NULL DEFAULT 3,
  ADD COLUMN violation_action ENUM('WARN', 'AUTO_SUBMIT', 'BLOCK') NOT NULL DEFAULT 'WARN';

ALTER TABLE exam_participants
  ADD COLUMN termination_reason VARCHAR(255) NULL;

CREATE TABLE IF NOT EXISTS exam_supervision_events (
  event_id CHAR(36) NOT NULL,
  exam_session_id BIGINT UNSIGNED NOT NULL,
  exam_participant_id BIGINT UNSIGNED NOT NULL,
  room_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  violation_type VARCHAR(80) NULL,
  duration_ms BIGINT UNSIGNED NULL,
  reason VARCHAR(500) NULL,
  actor VARCHAR(64) NULL,
  client_occurred_at DATETIME(3) NULL,
  server_received_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (event_id),
  KEY idx_exam_supervision_participant (exam_session_id, user_id, server_received_at),
  KEY idx_exam_supervision_room_time (room_id, server_received_at),
  KEY idx_exam_supervision_type_time (event_type, server_received_at),
  CONSTRAINT fk_supervision_exam FOREIGN KEY (exam_session_id)
    REFERENCES exam_sessions (exam_session_id) ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_supervision_participant FOREIGN KEY (exam_participant_id)
    REFERENCES exam_participants (exam_participant_id) ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_supervision_room FOREIGN KEY (room_id)
    REFERENCES rooms (room_id) ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_supervision_user FOREIGN KEY (user_id)
    REFERENCES users (user_id) ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS room_member_blocks (
  room_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  reason VARCHAR(500) NOT NULL,
  blocked_by VARCHAR(64) NOT NULL,
  blocked_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  unblocked_by VARCHAR(64) NULL,
  unblocked_at DATETIME(3) NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
    ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (room_id, user_id),
  KEY idx_room_member_blocks_active (user_id, is_active),
  CONSTRAINT fk_room_member_blocks_room FOREIGN KEY (room_id)
    REFERENCES rooms (room_id) ON UPDATE RESTRICT ON DELETE CASCADE,
  CONSTRAINT fk_room_member_blocks_user FOREIGN KEY (user_id)
    REFERENCES users (user_id) ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;
