USE vocaclass_db;

CREATE TABLE IF NOT EXISTS users (
  user_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  email VARCHAR(254) NULL,
  display_name VARCHAR(100) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  account_type ENUM('USER', 'ADMIN') NOT NULL DEFAULT 'USER',
  status ENUM('ACTIVE', 'DISABLED', 'DELETED') NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  UNIQUE KEY uq_users_username (username),
  UNIQUE KEY uq_users_email (email),
  KEY idx_users_status_created (status, created_at),
  KEY idx_users_display_name (display_name)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS login_history (
  login_history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  session_id CHAR(36) NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  remote_ip VARCHAR(45) NOT NULL,
  remote_port INT UNSIGNED NOT NULL,
  device_name VARCHAR(160) NULL,
  connected_at DATETIME(3) NOT NULL,
  login_at DATETIME(3) NOT NULL,
  logout_at DATETIME(3) NULL,
  disconnected_at DATETIME(3) NULL,
  status ENUM('ACTIVE', 'LOGGED_OUT', 'DISCONNECTED') NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (login_history_id),
  UNIQUE KEY uq_login_history_session (session_id),
  KEY idx_login_history_user_time (user_id, login_at),
  KEY idx_login_history_status (status, login_at),
  CONSTRAINT fk_login_history_user FOREIGN KEY (user_id) REFERENCES users (user_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS categories (
  category_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  description VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (category_id),
  UNIQUE KEY uq_categories_name (name)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS vocabulary (
  vocabulary_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  category_id BIGINT UNSIGNED NOT NULL,
  word VARCHAR(160) NOT NULL,
  ipa VARCHAR(160) NULL,
  part_of_speech VARCHAR(40) NULL,
  meaning_vi TEXT NOT NULL,
  example_en TEXT NULL,
  example_vi TEXT NULL,
  difficulty ENUM('BEGINNER', 'INTERMEDIATE', 'ADVANCED') NOT NULL DEFAULT 'BEGINNER',
  cefr_level VARCHAR(40) NULL,
  source_note VARCHAR(600) NOT NULL DEFAULT 'Source notes: database/DATA_SOURCES.md; exact-match IPA only when provided.',
  status ENUM('ACTIVE', 'ARCHIVED') NOT NULL DEFAULT 'ACTIVE',
  created_by BIGINT UNSIGNED NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (vocabulary_id),
  UNIQUE KEY uq_vocabulary_category_word (category_id, word),
  KEY idx_vocabulary_word (word),
  KEY idx_vocabulary_category_status (category_id, status),
  FULLTEXT KEY ft_vocabulary_search (word, meaning_vi),
  CONSTRAINT fk_vocabulary_category FOREIGN KEY (category_id) REFERENCES categories (category_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_vocabulary_creator FOREIGN KEY (created_by) REFERENCES users (user_id)
    ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS questions (
  question_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  category_id BIGINT UNSIGNED NULL,
  vocabulary_id BIGINT UNSIGNED NULL,
  prompt TEXT NOT NULL,
  explanation TEXT NULL,
  difficulty ENUM('BEGINNER', 'INTERMEDIATE', 'ADVANCED') NOT NULL DEFAULT 'BEGINNER',
  source_note VARCHAR(500) NOT NULL DEFAULT 'Created by VocaClass content editor; see database/DATA_SOURCES.md.',
  source_key VARCHAR(80) NULL,
  status ENUM('ACTIVE', 'ARCHIVED') NOT NULL DEFAULT 'ACTIVE',
  created_by BIGINT UNSIGNED NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (question_id),
  KEY idx_questions_status_difficulty (status, difficulty),
  KEY idx_questions_category (category_id),
  UNIQUE KEY uq_questions_source_key (source_key),
  CONSTRAINT fk_questions_category FOREIGN KEY (category_id) REFERENCES categories (category_id)
    ON UPDATE RESTRICT ON DELETE SET NULL,
  CONSTRAINT fk_questions_vocabulary FOREIGN KEY (vocabulary_id) REFERENCES vocabulary (vocabulary_id)
    ON UPDATE RESTRICT ON DELETE SET NULL,
  CONSTRAINT fk_questions_creator FOREIGN KEY (created_by) REFERENCES users (user_id)
    ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS answers (
  answer_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  question_id BIGINT UNSIGNED NOT NULL,
  answer_text VARCHAR(500) NOT NULL,
  is_correct BOOLEAN NOT NULL DEFAULT FALSE,
  sort_order TINYINT UNSIGNED NOT NULL,
  PRIMARY KEY (answer_id),
  UNIQUE KEY uq_answers_question_order (question_id, sort_order),
  KEY idx_answers_question (question_id),
  CONSTRAINT fk_answers_question FOREIGN KEY (question_id) REFERENCES questions (question_id)
    ON UPDATE RESTRICT ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS rooms (
  room_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  room_code CHAR(6) NOT NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  name VARCHAR(120) NOT NULL,
  max_members SMALLINT UNSIGNED NOT NULL DEFAULT 50,
  question_count SMALLINT UNSIGNED NOT NULL DEFAULT 4,
  exam_duration_seconds INT UNSIGNED NOT NULL DEFAULT 600,
  password_hash VARCHAR(100) NULL,
  status ENUM('OPEN', 'PLAYING', 'CLOSED') NOT NULL DEFAULT 'OPEN',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  closed_at DATETIME NULL,
  PRIMARY KEY (room_id),
  UNIQUE KEY uq_rooms_code (room_code),
  KEY idx_rooms_status_created (status, created_at),
  KEY idx_rooms_owner_created (created_by, created_at),
  CONSTRAINT chk_rooms_capacity CHECK (max_members BETWEEN 2 AND 200),
  CONSTRAINT chk_rooms_question_count CHECK (question_count BETWEEN 1 AND 100),
  CONSTRAINT chk_rooms_exam_duration CHECK (exam_duration_seconds BETWEEN 60 AND 7200),
  CONSTRAINT fk_rooms_creator FOREIGN KEY (created_by) REFERENCES users (user_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS room_members (
  room_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  status ENUM('ACTIVE', 'LEFT', 'DISCONNECTED') NOT NULL DEFAULT 'ACTIVE',
  joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  left_at DATETIME NULL,
  PRIMARY KEY (room_id, user_id),
  KEY idx_room_members_user_status (user_id, status),
  CONSTRAINT fk_room_members_room FOREIGN KEY (room_id) REFERENCES rooms (room_id)
    ON UPDATE RESTRICT ON DELETE CASCADE,
  CONSTRAINT fk_room_members_user FOREIGN KEY (user_id) REFERENCES users (user_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS exam_sessions (
  exam_session_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  room_id BIGINT UNSIGNED NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  title VARCHAR(160) NOT NULL,
  question_count SMALLINT UNSIGNED NOT NULL,
  duration_seconds INT UNSIGNED NOT NULL,
  status ENUM('RUNNING', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'RUNNING',
  started_at DATETIME(3) NOT NULL,
  ends_at DATETIME(3) NOT NULL,
  completed_at DATETIME(3) NULL,
  PRIMARY KEY (exam_session_id),
  KEY idx_exam_sessions_creator_time (created_by, started_at),
  KEY idx_exam_sessions_room_time (room_id, started_at),
  KEY idx_exam_sessions_status_end (status, ends_at),
  CONSTRAINT fk_exam_sessions_room FOREIGN KEY (room_id) REFERENCES rooms (room_id)
    ON UPDATE RESTRICT ON DELETE SET NULL,
  CONSTRAINT fk_exam_sessions_creator FOREIGN KEY (created_by) REFERENCES users (user_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS exam_questions (
  exam_session_id BIGINT UNSIGNED NOT NULL,
  question_id BIGINT UNSIGNED NOT NULL,
  position SMALLINT UNSIGNED NOT NULL,
  PRIMARY KEY (exam_session_id, question_id),
  UNIQUE KEY uq_exam_question_position (exam_session_id, position),
  CONSTRAINT fk_exam_questions_session FOREIGN KEY (exam_session_id) REFERENCES exam_sessions (exam_session_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_exam_questions_question FOREIGN KEY (question_id) REFERENCES questions (question_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS exam_participants (
  exam_participant_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  exam_session_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  score SMALLINT UNSIGNED NOT NULL DEFAULT 0,
  status ENUM('IN_PROGRESS', 'COMPLETED', 'DISCONNECTED') NOT NULL DEFAULT 'IN_PROGRESS',
  started_at DATETIME(3) NOT NULL,
  completed_at DATETIME(3) NULL,
  PRIMARY KEY (exam_participant_id),
  UNIQUE KEY uq_exam_participants_user (exam_session_id, user_id),
  KEY idx_exam_participants_user_time (user_id, completed_at),
  KEY idx_exam_participants_rank (exam_session_id, score),
  CONSTRAINT fk_exam_participants_session FOREIGN KEY (exam_session_id) REFERENCES exam_sessions (exam_session_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_exam_participants_user FOREIGN KEY (user_id) REFERENCES users (user_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS exam_answers (
  exam_participant_id BIGINT UNSIGNED NOT NULL,
  question_id BIGINT UNSIGNED NOT NULL,
  selected_answer_id BIGINT UNSIGNED NULL,
  is_correct BOOLEAN NOT NULL DEFAULT FALSE,
  answered_at DATETIME(3) NULL,
  PRIMARY KEY (exam_participant_id, question_id),
  KEY idx_exam_answers_question (question_id),
  CONSTRAINT fk_exam_answers_participant FOREIGN KEY (exam_participant_id) REFERENCES exam_participants (exam_participant_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_exam_answers_question FOREIGN KEY (question_id) REFERENCES questions (question_id)
    ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_exam_answers_option FOREIGN KEY (selected_answer_id) REFERENCES answers (answer_id)
    ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE=InnoDB;
