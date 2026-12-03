-- 第 1 周脚本已废弃：v2.1 起不再使用 user_taste、email_code 及 user.credit_score 旧结构。
-- v2.1 建库顺序：
--   1. 新建并选中空库（本地 v2.1 库为 fandazi_v211）
--   2. 执行 sql/v2.1.1-fixed.sql
--   3. 执行 sql/v2.1.2-patch.sql
--   4. 执行本文件，仅导入食堂/窗口/菜品种子数据
-- 本文件不建表、不切换数据库；种子数据只应执行一次。

INSERT INTO canteen (name) VALUES
  ('荔园食堂'),
  ('风华食堂'),
  ('文山食堂'),
  ('西南食堂')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO stall (canteen_id, name)
SELECT id, '一楼套餐窗口' FROM canteen WHERE name = '荔园食堂';
INSERT INTO stall (canteen_id, name)
SELECT id, '二楼麻辣烫' FROM canteen WHERE name = '荔园食堂';
INSERT INTO stall (canteen_id, name)
SELECT id, '风华面档' FROM canteen WHERE name = '风华食堂';
INSERT INTO stall (canteen_id, name)
SELECT id, '风华小炒' FROM canteen WHERE name = '风华食堂';
INSERT INTO stall (canteen_id, name)
SELECT id, '文山自选' FROM canteen WHERE name = '文山食堂';
INSERT INTO stall (canteen_id, name)
SELECT id, '西南粉面' FROM canteen WHERE name = '西南食堂';

INSERT INTO dish (stall_id, name, is_signature)
SELECT id, '荔枝鸡腿饭', 1 FROM stall WHERE name = '一楼套餐窗口';
INSERT INTO dish (stall_id, name, is_signature)
SELECT id, '番茄肥牛米线', 1 FROM stall WHERE name = '二楼麻辣烫';
INSERT INTO dish (stall_id, name, is_signature)
SELECT id, '牛肉汤面', 1 FROM stall WHERE name = '风华面档';
INSERT INTO dish (stall_id, name, is_signature)
SELECT id, '农家小炒肉', 1 FROM stall WHERE name = '风华小炒';
INSERT INTO dish (stall_id, name, is_signature)
SELECT id, '香菇滑鸡', 1 FROM stall WHERE name = '文山自选';
INSERT INTO dish (stall_id, name, is_signature)
SELECT id, '桂林米粉', 1 FROM stall WHERE name = '西南粉面';
