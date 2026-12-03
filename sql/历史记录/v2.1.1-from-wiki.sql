-- 饭搭子完整建表稿 v2.1.1（2026-11-29）
-- 当前成员保存在party.member_ids；user_party_record只保存参加历史。
-- user_profile同一行保存总信用分、违规记录JSON数组及口味，不把违规混进参加历史。
-- 不创建party_member、behavior_event、user_taste、email_code；验证码使用Redis。
-- MySQL 8.0.17+ / InnoDB / utf8mb4；逻辑引用，不建物理FOREIGN KEY。
-- 空白库建表稿。已有业务库需核对迁移，本轮未修改真实业务数据库。

CREATE DATABASE IF NOT EXISTS fandazi
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
USE fandazi;
SET NAMES utf8mb4;

-- user
CREATE TABLE user (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  openid        VARCHAR(64)  NOT NULL UNIQUE COMMENT '微信 openid',
  nickname      VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '昵称',
  avatar        VARCHAR(255) NOT NULL DEFAULT '' COMMENT '头像',
  college       VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '学院',
  grade         VARCHAR(16)  NOT NULL DEFAULT '' COMMENT '年级，如 2024',
  campus_email  VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '校园邮箱',
  verify_status TINYINT      NOT NULL DEFAULT 0 COMMENT '校园认证状态 0未认证 1待审核 2已通过 3已驳回',
  verified      TINYINT      NOT NULL DEFAULT 0 COMMENT '0未认证 1已认证',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '账户状态 1正常 2受限 0封禁',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '用户';

-- user_profile
CREATE TABLE user_profile (
  user_id           BIGINT PRIMARY KEY COMMENT '用户ID，逻辑关联user.id，一对一',
  credit_score      INT NOT NULL DEFAULT 100 COMMENT '当前总信用分；第二周不扣分',
  violation_records JSON NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '违规及信用处理记录数组，和总信用分放一起',
  taste_tags        JSON NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '口味枚举数组：SPICY/LIGHT/VEGETARIAN/HALAL',
  CONSTRAINT chk_profile_taste_tags CHECK (JSON_SCHEMA_VALID('{"type":"array","uniqueItems":true,"maxItems":5,"items":{"type":"string","enum":["SPICY","LIGHT","VEGETARIAN","HALAL"]}}', taste_tags)),
  CONSTRAINT chk_profile_violations CHECK (JSON_SCHEMA_VALID('{"type":"array","items":{"type":"object","additionalProperties":false,"required":["event_key","party_id","event_type","occurred_at","credit_change","credit_applied_at"],"properties":{"event_key":{"type":"string","pattern":"^LATE_EXIT:[1-9][0-9]{0,18}$"},"party_id":{"type":"string","pattern":"^[1-9][0-9]{0,18}$"},"event_type":{"type":"string","enum":["LATE_EXIT"]},"occurred_at":{"type":"string","pattern":"^[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}$"},"credit_change":{"type":"integer","minimum":-2147483648,"maximum":2147483647},"credit_applied_at":{"type":["string","null"]}}}}', violation_records))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '用户画像、总信用分及违规记录';

-- canteen
CREATE TABLE canteen (
  id      BIGINT PRIMARY KEY AUTO_INCREMENT,
  name    VARCHAR(32) NOT NULL UNIQUE,
  location VARCHAR(64) NOT NULL DEFAULT '' COMMENT '位置',
  enabled TINYINT     NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '食堂';

-- stall
CREATE TABLE stall (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  canteen_id BIGINT      NOT NULL,
  name       VARCHAR(32) NOT NULL,
  KEY idx_canteen (canteen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '窗口';

-- dish
CREATE TABLE dish (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  stall_id      BIGINT      NOT NULL,
  name          VARCHAR(32) NOT NULL,
  is_signature  TINYINT     NOT NULL DEFAULT 0 COMMENT '招牌菜',
  KEY idx_stall (stall_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '菜品';

-- spin_log
CREATE TABLE spin_log (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id    BIGINT   NOT NULL,
  canteen_id BIGINT   NOT NULL,
  stall_id   BIGINT   NOT NULL,
  dish_id    BIGINT   NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '随机转盘成功记录，用于后端统计每人每日15次上限';

-- party
CREATE TABLE party (
  id            BIGINT       PRIMARY KEY AUTO_INCREMENT,
  owner_id      BIGINT       NOT NULL COMMENT '发起人，user.id',
  meal_time     DATETIME     NOT NULL COMMENT '约饭时间',
  canteen_id    BIGINT       NOT NULL COMMENT '食堂，canteen.id',
  window_name   VARCHAR(32)  NULL DEFAULT NULL COMMENT '窗口或店铺名称，选填，未填为 NULL',
  max_count     TINYINT      NOT NULL COMMENT '人数上限，2到6，含发起人',
  current_count TINYINT      NOT NULL DEFAULT 1 COMMENT '当前人数，等于member_ids长度，含发起人',
  member_ids    JSON         NOT NULL COMMENT '当前成员ID数组，含发起人；数值型BIGINT，最多6人',
  pay_type      TINYINT      NOT NULL COMMENT '付款方式 1AA 2各付各的 3发起人先付，必填无默认值',
  remark        VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1报名中 2已满员 3已取消 4已结束',
  cancelled_at  DATETIME     NULL DEFAULT NULL COMMENT '取消时间，发起人取消饭局时写入，未取消为 NULL',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_owner (owner_id, created_at),
  KEY idx_members ((CAST(member_ids AS UNSIGNED ARRAY))),
  KEY idx_status_time (status, meal_time),
  KEY idx_canteen (canteen_id),
  CONSTRAINT chk_party_max_count CHECK (max_count BETWEEN 2 AND 6),
  CONSTRAINT chk_party_current_count CHECK (current_count >= 1 AND current_count  max_count AND current_count = JSON_LENGTH(member_ids)),
  CONSTRAINT chk_party_member_ids CHECK (JSON_SCHEMA_VALID('{"type":"array","minItems":1,"maxItems":6,"uniqueItems":true,"items":{"type":"integer","minimum":1,"maximum":9223372036854775807}}', member_ids)),
  CONSTRAINT chk_party_owner_member CHECK (JSON_CONTAINS(member_ids, CAST(owner_id AS JSON))),
  CONSTRAINT chk_party_cancelled_at CHECK ((status = 3 AND cancelled_at IS NOT NULL) OR (status <> 3 AND cancelled_at IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '饭局';

-- user_party_record
CREATE TABLE user_party_record (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id    BIGINT NOT NULL COMMENT '用户ID，逻辑归属user.id',
  party_id   BIGINT NOT NULL COMMENT '参加的饭局业务ID；普通字段，ER不连party',
  joined_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次加入时间',
  left_at    DATETIME NULL DEFAULT NULL COMMENT '最近退出时间，当前未退出为NULL',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_user_party (user_id, party_id),
  KEY idx_user_joined (user_id, joined_at, id),
  KEY idx_party (party_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT '用户参加饭局历史，仅保存参与信息';

