# 数据库建库入口

> **集合助手版（2026-12-15 起）**：当前分支的建库基线是 `collection-assistant.sql`（17 表 / 34 外键），
> 本地演示种子是 `local-seed-meeting.sql`。下面的 v2.1 说明和 `v2.1.*.sql`、`local-seed.sql` 只作历史留存。

验收基线：MySQL 8.0.17+。

1. 新建空库并选中（本地示例 `fandazi_v211`，官方稿默认 `fandazi`）。`v2.1.1-fixed.sql` 和 `v2.1.2-patch.sql` 都不硬编码库名，执行前先 `USE 你的库名;`。
2. 执行 `v2.1.1-fixed.sql`：空白库完整建表稿，不创建 `party_member`、`behavior_event`、`user_taste`、`email_code`。
3. 执行 `v2.1.2-patch.sql`：`campus_email` 改为可空并加全局唯一键；回填历史饭局当前成员到 `user_party_record`。该脚本的 `ADD UNIQUE` 不是幂等的，只能对未加过唯一键的库执行一次。
4. 执行 `week1.sql`：仅导入食堂、窗口、菜品种子数据，只执行一次。

## MariaDB 本地开发

MariaDB 10.11 不支持官方稿里的 `JSON_SCHEMA_VALID`、数组索引和 `CAST(... AS JSON)`，用 `v2.1.1-mariadb-compat.sql` 代替 `v2.1.1-fixed.sql`，再执行 `v2.1.2-patch.sql`。

兼容版去掉了数据库层 JSON Schema 校验，应用层必须自行保证 `party.member_ids`、`user_profile.violation_records`、`user_profile.taste_tags` 的格式正确。

## 不要执行

`v2.1.1-from-wiki.sql` 是从 Wiki 逐字复制的原稿，只用于对照，不保证可直接执行。旧版 `party_member`、`behavior_event`、`user_taste`、`email_code` 不再建表；邮箱验证码存 Redis。
