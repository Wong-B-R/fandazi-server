DROP TABLE IF EXISTS food_image;
DROP TABLE IF EXISTS dish_review_request;
DROP TABLE IF EXISTS dish_review_image;
DROP TABLE IF EXISTS dish_review;
DROP TABLE IF EXISTS dish;
-- 集合助手版 H2 内存测试库结构（只用于测试，不触碰团队数据库）
-- 与 sql/collection-assistant.sql 字段、唯一键、外键对齐（H2 MySQL 模式；注释省略）。
DROP TABLE IF EXISTS party_seat_pin;
DROP TABLE IF EXISTS party_message;
DROP TABLE IF EXISTS party_location;
DROP TABLE IF EXISTS system_notification;
DROP TABLE IF EXISTS user_party_record;
DROP TABLE IF EXISTS party_window;
DROP TABLE IF EXISTS party;
DROP TABLE IF EXISTS canteen_facility;
DROP TABLE IF EXISTS stall;
DROP TABLE IF EXISTS canteen;
DROP TABLE IF EXISTS campus_verification_request;
DROP TABLE IF EXISTS user_profile;
DROP TABLE IF EXISTS user;

CREATE TABLE user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  phone_lookup_hash VARBINARY(32),
  phone_last4 VARCHAR(4),
  phone_verified_at DATETIME,
  openid VARCHAR(64),
  nickname VARCHAR(32) NOT NULL DEFAULT '',
  avatar VARCHAR(255) NOT NULL DEFAULT '',
  role VARCHAR(16) NOT NULL DEFAULT 'USER',
  verify_status TINYINT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_user_phone UNIQUE (phone_lookup_hash),
  CONSTRAINT uk_user_openid UNIQUE (openid)
);

CREATE TABLE user_profile (
  user_id BIGINT PRIMARY KEY,
  credit_score INT NOT NULL DEFAULT 100,
  violation_records VARCHAR(4000),
  CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES user (id)
);

CREATE TABLE campus_verification_request (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  document_type VARCHAR(16) NOT NULL,
  school_name VARCHAR(64) NOT NULL,
  document_object_key VARCHAR(512) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  reviewed_by BIGINT,
  reviewed_at DATETIME,
  pending_guard TINYINT DEFAULT 1,
  CONSTRAINT uk_cert_user_pending UNIQUE (user_id, pending_guard),
  CONSTRAINT fk_cert_applicant FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_cert_reviewer FOREIGN KEY (reviewed_by) REFERENCES user (id)
);

CREATE TABLE canteen (
  id BIGINT PRIMARY KEY,
  name VARCHAR(32) NOT NULL,
  location VARCHAR(64) NOT NULL DEFAULT '',
  enabled TINYINT NOT NULL DEFAULT 1,
  cover_image_key VARCHAR(512),
  cover_updated_by BIGINT,
  cover_updated_at DATETIME,
  CONSTRAINT uk_canteen_name UNIQUE (name),
  CONSTRAINT fk_canteen_cover_admin FOREIGN KEY (cover_updated_by) REFERENCES user (id)
);

CREATE TABLE stall (
  id BIGINT PRIMARY KEY,
  canteen_id BIGINT NOT NULL,
  name VARCHAR(32) NOT NULL,
  floor_label VARCHAR(8),
  enabled TINYINT NOT NULL DEFAULT 1,
  CONSTRAINT uk_stall_canteen_floor_name UNIQUE (canteen_id, floor_label, name),
  CONSTRAINT uk_stall_floor_ref UNIQUE (canteen_id, floor_label, id),
  CONSTRAINT fk_stall_canteen FOREIGN KEY (canteen_id) REFERENCES canteen (id)
);

CREATE TABLE canteen_facility (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  canteen_id BIGINT NOT NULL,
  floor_label VARCHAR(8) NOT NULL,
  name VARCHAR(40) NOT NULL,
  enabled TINYINT NOT NULL DEFAULT 1,
  CONSTRAINT uk_facility_floor_name UNIQUE (canteen_id, floor_label, name),
  CONSTRAINT uk_facility_floor_ref UNIQUE (canteen_id, floor_label, id),
  CONSTRAINT fk_facility_hall FOREIGN KEY (canteen_id) REFERENCES canteen (id)
);

CREATE TABLE party (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_id BIGINT NOT NULL,
  title VARCHAR(24) NOT NULL,
  meal_time DATETIME NOT NULL,
  canteen_id BIGINT NOT NULL,
  gathering_point VARCHAR(40),
  sign_food_code VARCHAR(24),
  sign_no VARCHAR(3),
  sign_active TINYINT,
  chat_last_seq BIGINT NOT NULL DEFAULT 0,
  max_count TINYINT NOT NULL,
  remark VARCHAR(255),
  status TINYINT NOT NULL DEFAULT 1,
  cancelled_at DATETIME,
  finished_at DATETIME,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_party_active_sign UNIQUE (canteen_id, sign_no, sign_active),
  CONSTRAINT uk_party_hall UNIQUE (id, canteen_id),
  CONSTRAINT uk_party_host UNIQUE (id, owner_id),
  CONSTRAINT fk_party_owner FOREIGN KEY (owner_id) REFERENCES user (id),
  CONSTRAINT fk_party_canteen FOREIGN KEY (canteen_id) REFERENCES canteen (id)
);

CREATE TABLE party_window (
  party_id BIGINT NOT NULL,
  stall_id BIGINT NOT NULL,
  added_by_user_id BIGINT,
  added_at DATETIME,
  PRIMARY KEY (party_id, stall_id),
  CONSTRAINT fk_party_window_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_party_window_stall FOREIGN KEY (stall_id) REFERENCES stall (id),
  CONSTRAINT fk_party_window_user FOREIGN KEY (added_by_user_id) REFERENCES user (id)
);

CREATE TABLE user_party_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  party_id BIGINT NOT NULL,
  selected_stall_id BIGINT,
  joined_at DATETIME NOT NULL,
  left_at DATETIME,
  chat_join_seq BIGINT NOT NULL DEFAULT 0,
  last_read_seq BIGINT NOT NULL DEFAULT 0,
  membership_version BIGINT NOT NULL DEFAULT 1,
  last_exit_at DATETIME,
  last_exit_kind VARCHAR(12),
  departed_at DATETIME,
  arrived_at DATETIME,
  reminder_minutes TINYINT,
  reminder_config_version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_member_user_party UNIQUE (user_id, party_id),
  CONSTRAINT fk_member_user FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_member_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_member_party_window FOREIGN KEY (party_id, selected_stall_id) REFERENCES party_window (party_id, stall_id)
);

CREATE TABLE system_notification (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  recipient_id BIGINT NOT NULL,
  actor_id BIGINT,
  party_id BIGINT,
  verification_request_id BIGINT,
  type VARCHAR(24) NOT NULL,
  event_key VARCHAR(128) NOT NULL,
  title VARCHAR(120) NOT NULL,
  body VARCHAR(512) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  read_at DATETIME,
  popup_handled_at DATETIME,
  CONSTRAINT uk_notice_event UNIQUE (recipient_id, event_key),
  CONSTRAINT fk_notice_recipient FOREIGN KEY (recipient_id) REFERENCES user (id),
  CONSTRAINT fk_notice_actor FOREIGN KEY (actor_id) REFERENCES user (id),
  CONSTRAINT fk_notice_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_notice_cert FOREIGN KEY (verification_request_id) REFERENCES campus_verification_request (id)
);

CREATE TABLE party_location (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  party_id BIGINT NOT NULL,
  canteen_id BIGINT NOT NULL,
  author_id BIGINT NOT NULL,
  agreed_marker TINYINT,
  floor_label VARCHAR(8) NOT NULL,
  stall_id BIGINT,
  facility_id BIGINT,
  anchor_name VARCHAR(40) NOT NULL,
  direction_code VARCHAR(16),
  distance_code VARCHAR(12),
  by_window TINYINT NOT NULL DEFAULT 0,
  by_wall TINYINT NOT NULL DEFAULT 0,
  by_aisle TINYINT NOT NULL DEFAULT 0,
  table_kind VARCHAR(12),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_location_agreed UNIQUE (party_id, agreed_marker),
  CONSTRAINT uk_location_source UNIQUE (party_id, author_id, id),
  CONSTRAINT fk_location_party FOREIGN KEY (party_id, canteen_id) REFERENCES party (id, canteen_id),
  CONSTRAINT fk_location_author FOREIGN KEY (author_id, party_id) REFERENCES user_party_record (user_id, party_id),
  CONSTRAINT fk_location_stall FOREIGN KEY (canteen_id, floor_label, stall_id) REFERENCES stall (canteen_id, floor_label, id),
  CONSTRAINT fk_location_facility FOREIGN KEY (canteen_id, floor_label, facility_id) REFERENCES canteen_facility (canteen_id, floor_label, id)
);

CREATE TABLE party_message (
  party_id BIGINT NOT NULL,
  seq BIGINT NOT NULL,
  sender_id BIGINT NOT NULL,
  membership_version BIGINT NOT NULL,
  client_msg_id VARBINARY(64) NOT NULL,
  payload_hash VARBINARY(32) NOT NULL,
  message_kind VARCHAR(16) NOT NULL,
  phrase_code VARCHAR(40),
  phrase_version SMALLINT NOT NULL DEFAULT 1,
  late_minutes TINYINT,
  location_id BIGINT,
  sent_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (party_id, seq),
  CONSTRAINT uk_msg_retry UNIQUE (party_id, sender_id, membership_version, client_msg_id),
  CONSTRAINT uk_msg_location UNIQUE (party_id, location_id),
  CONSTRAINT fk_msg_member FOREIGN KEY (sender_id, party_id) REFERENCES user_party_record (user_id, party_id),
  CONSTRAINT fk_msg_location FOREIGN KEY (party_id, sender_id, location_id) REFERENCES party_location (party_id, author_id, id)
);

CREATE TABLE party_seat_pin (
  party_id BIGINT PRIMARY KEY,
  location_id BIGINT NOT NULL,
  pinned_by BIGINT NOT NULL,
  pinned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_pin_host FOREIGN KEY (party_id, pinned_by) REFERENCES party (id, owner_id),
  CONSTRAINT fk_pin_message FOREIGN KEY (party_id, location_id) REFERENCES party_message (party_id, location_id)
);

CREATE TABLE dish (
  id BIGINT NOT NULL AUTO_INCREMENT,
  stall_id BIGINT NOT NULL,
  name VARCHAR(32) NOT NULL,
  is_signature TINYINT NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  cover_image_key VARCHAR(512) NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_dish_stall FOREIGN KEY (stall_id) REFERENCES stall (id)
);

CREATE TABLE dish_review (
  id BIGINT NOT NULL AUTO_INCREMENT,
  dish_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  party_id BIGINT NULL,
  origin VARCHAR(16) NOT NULL,
  context_key BIGINT NULL,
  live_marker TINYINT NULL DEFAULT 1,
  rating TINYINT NOT NULL,
  comment VARCHAR(200) NULL,
  revision BIGINT NOT NULL DEFAULT 1,
  audit_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  audit_trace_id VARBINARY(128) NULL,
  reviewed_by BIGINT NULL,
  reviewed_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted_at DATETIME NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_review_dish FOREIGN KEY (dish_id) REFERENCES dish (id),
  CONSTRAINT fk_review_author FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_review_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_review_admin FOREIGN KEY (reviewed_by) REFERENCES user (id)
);

CREATE TABLE dish_review_image (
  review_id BIGINT NOT NULL,
  review_revision BIGINT NOT NULL,
  position TINYINT NOT NULL,
  object_key VARCHAR(512) NOT NULL,
  media_audit_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  audit_trace_id VARBINARY(128) NULL,
  PRIMARY KEY (review_id, review_revision, position),
  CONSTRAINT fk_review_image_review FOREIGN KEY (review_id) REFERENCES dish_review (id)
);

CREATE TABLE dish_review_request (
  user_id BIGINT NOT NULL,
  request_id VARBINARY(64) NOT NULL,
  review_id BIGINT NOT NULL,
  review_revision BIGINT NOT NULL,
  payload_hash BINARY(32) NOT NULL,
  accepted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, request_id),
  CONSTRAINT fk_review_request_user FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_review_request_review FOREIGN KEY (review_id) REFERENCES dish_review (id)
);
CREATE TABLE food_image (
  object_key VARCHAR(64) PRIMARY KEY,
  owner_id BIGINT NOT NULL,
  purpose VARCHAR(12) NOT NULL,
  mime VARCHAR(16) NOT NULL,
  content BLOB NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_food_image_owner FOREIGN KEY(owner_id) REFERENCES user(id)
);
