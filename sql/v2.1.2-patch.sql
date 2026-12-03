-- 饭搭子补丁 v2.1.2（2026-11-29，基于 v2.1.1）
-- 后端提的两条：
--   1. user.campus_email 补全局唯一，防止并发认证同一邮箱重复成功
--   2. 历史饭局的当前成员回填 user_party_record，否则详情接口 joinedAt 缺失
-- 只加一个唯一键加一次数据回填，不动表结构主体。在 v2.1.1 建表稿之后执行。
-- 有真实库先备份；campus_email 有重复的先人工合并，再建唯一键。

-- 本地 v2.1 库名是 fandazi_v211；官方稿写的是 fandazi。
-- 如果使用其他库名，请改这一行或先手动选中目标库。
USE fandazi_v211;

-- 一、campus_email 全局唯一
-- 未认证用户的 campus_email 是空串，多个空串会撞唯一键，先改成 NULL
-- （MySQL 的唯一键允许多个 NULL 共存，语义：未认证 = NULL）
ALTER TABLE user
  MODIFY COLUMN campus_email VARCHAR(64) NULL DEFAULT NULL
  COMMENT '校园邮箱，认证成功后写入，全局唯一；未认证为 NULL';

UPDATE user SET campus_email = NULL WHERE campus_email = '';

-- 建唯一键前先查重。查出行就先人工处理（合并账号或清掉错的那条），
-- 不处理的话下面这条 ALTER 会以重复键错误失败，属于故意拦截。
SELECT campus_email, COUNT(*) AS cnt
  FROM user
 WHERE campus_email IS NOT NULL
 GROUP BY campus_email
HAVING cnt > 1;

ALTER TABLE user ADD UNIQUE KEY uk_user_campus_email (campus_email);

-- 二、历史饭局当前成员回填 user_party_record
-- 成员权威在 party.member_ids，详情的 joinedAt 只能从参加记录出，
-- v2.1.1 之前产生的饭局成员没有记录。回填口径：
--   真实加入时间无法考证，统一按建局时间 party.created_at 近似；
--   有备份的局先用备份还原，再跑本脚本（幂等，可重复执行）。
-- 只补 member_ids 里存在且真实用户表里有的 ID；发起人也在数组里，一并补。
INSERT INTO user_party_record (user_id, party_id, joined_at, left_at)
SELECT jt.uid, p.id, p.created_at, NULL
  FROM party p
  JOIN JSON_TABLE(p.member_ids, '$[*]' COLUMNS (uid BIGINT PATH '$')) jt
  JOIN user u ON u.id = jt.uid
 WHERE NOT EXISTS (
       SELECT 1 FROM user_party_record r
        WHERE r.user_id = jt.uid AND r.party_id = p.id);

-- 三、验收
-- 3.1 每个饭局的每个成员都有参加记录，查不出为通过
SELECT p.id AS party_id, jt.uid AS missing_user_id
  FROM party p
  JOIN JSON_TABLE(p.member_ids, '$[*]' COLUMNS (uid BIGINT PATH '$')) jt
 WHERE NOT EXISTS (
       SELECT 1 FROM user_party_record r
        WHERE r.user_id = jt.uid AND r.party_id = p.id);

-- 3.2 member_ids 里指向不存在用户的脏数据，查出的要人工处理
SELECT p.id AS party_id, jt.uid AS unknown_user_id
  FROM party p
  JOIN JSON_TABLE(p.member_ids, '$[*]' COLUMNS (uid BIGINT PATH '$')) jt
  LEFT JOIN user u ON u.id = jt.uid
 WHERE u.id IS NULL;

-- 3.3 重复邮箱已清零，查不出为通过
SELECT campus_email, COUNT(*) AS cnt
  FROM user
 WHERE campus_email IS NOT NULL
 GROUP BY campus_email
HAVING cnt > 1;
