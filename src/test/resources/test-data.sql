-- 用户：1=张润琪(发起人)，2=蔡鑫(查询者)，3=周星宇(已加入)，4=已退出成员
INSERT INTO user (id, openid, nickname, avatar) VALUES
  (1, 'openid-1', '张润琪', ''),
  (2, 'openid-2', '蔡鑫', ''),
  (3, 'openid-3', '周星宇', ''),
  (4, 'openid-4', '退出的人', '');

INSERT INTO canteen (id, name) VALUES
  (1, '荔园食堂'),
  (2, '风华食堂');

-- 饭局1：status=1 报名中；饭局2：status=3 已取消+cancelled_at 非空；饭局3：蔡鑫自己创建
INSERT INTO party (id, owner_id, meal_time, canteen_id, window_name, max_count, current_count, pay_type, remark, status, cancelled_at) VALUES
  (1, 1, '2026-12-02 12:00:00', 1, '一楼套餐窗口', 4, 2, 1, '荔园午饭搭子', 1, NULL),
  (2, 1, '2026-12-02 18:00:00', 2, '风华面档',     2, 1, 1, '风华晚饭',     3, '2026-12-01 10:00:00'),
  (3, 2, '2026-12-03 12:00:00', 1, '二楼麻辣烫',   3, 0, 1, '蔡鑫自己发起的局', 1, NULL);

-- 参与记录：蔡鑫(2)加入饭局1和2；用户4已退出饭局1(left_at 非空)
INSERT INTO user_party_record (user_id, party_id, joined_at, left_at) VALUES
  (2, 1, '2026-12-01 11:00:00', NULL),
  (3, 1, '2026-12-01 11:05:00', NULL),
  (4, 1, '2026-12-01 11:10:00', '2026-12-01 11:30:00'),
  (2, 2, '2026-12-01 11:00:00', NULL);
