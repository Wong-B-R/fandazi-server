-- 张润琪负责的接口（发起饭局 / 取消饭局）依赖的表结构
-- 在 fandazi 库执行，前提是已经执行过 week1.sql
--
-- ⚠ 注意：本文件与仓库里 sql/week2.sql（组员7 的 v1.3）的 party 定义不一致：
--    week2.sql 的 party 没有 member_ids，成员关系放在 party_member 表，行为事件放在 behavior_event 表；
--    而 Apifox 接口契约（发起饭局）明确写的是“插入 party(member_ids=[发起人]) 与 user_party_record”，
--    本文件按接口契约建表，代码也是按这套表写的。
--    交付前请先和组员7 确认以哪一份为准，避免两边建出两套不同的表。

USE fandazi;

-- 饭局
CREATE TABLE IF NOT EXISTS party (
  id            BIGINT       PRIMARY KEY AUTO_INCREMENT,
  owner_id      BIGINT       NOT NULL COMMENT '发起人，user.id',
  meal_time     DATETIME     NOT NULL COMMENT '开餐时间',
  canteen_id    BIGINT       NOT NULL COMMENT '食堂，canteen.id',
  window_name   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '窗口名，未填存空串，接口返回 null',
  max_count     INT          NOT NULL DEFAULT 4 COMMENT '人数上限，含发起人，2到6',
  current_count INT          NOT NULL DEFAULT 1 COMMENT '当前人数，含发起人',
  member_ids    VARCHAR(255) NOT NULL DEFAULT '' COMMENT '成员ID逗号串，如 2,1',
  pay_type      TINYINT      NOT NULL DEFAULT 1 COMMENT '付款方式 1AA 2各付各的 3发起人先付',
  remark        VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1报名中 2已满员 3已取消 4已结束',
  cancelled_at  DATETIME     DEFAULT NULL COMMENT '取消时间，仅 status=3 时有值',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_owner (owner_id),
  KEY idx_status_time (status, meal_time),
  KEY idx_canteen (canteen_id)
) COMMENT '饭局';

-- 用户参与饭局记录：left_at 为空表示还在局里
CREATE TABLE IF NOT EXISTS user_party_record (
  id        BIGINT   PRIMARY KEY AUTO_INCREMENT,
  user_id   BIGINT   NOT NULL COMMENT '用户ID',
  party_id  BIGINT   NOT NULL COMMENT '饭局ID',
  joined_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
  left_at   DATETIME DEFAULT NULL COMMENT '退出时间，NULL 表示未退出',
  KEY idx_user_party (user_id, party_id),
  KEY idx_party (party_id)
) COMMENT '用户参与饭局记录';

-- 用户画像：信用分 + 违规记录（迟退等）
CREATE TABLE IF NOT EXISTS user_profile (
  user_id           BIGINT       PRIMARY KEY COMMENT '用户ID',
  credit_score      INT          NOT NULL DEFAULT 100 COMMENT '鸽子信用分',
  violation_records JSON         DEFAULT NULL COMMENT '违规记录数组',
  taste_tags        VARCHAR(255) NOT NULL DEFAULT '' COMMENT '口味标签',
  created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) COMMENT '用户画像';
