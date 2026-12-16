-- 集合助手版本地演示/测试种子（本地 MariaDB 或 MySQL 8，可按需执行一次）
-- 账号说明：
--   1 小林、2 王沐晨、3 周同学、7 赵同学  校园认证通过、账户正常（USER）
--   4 新同学                               未认证（USER），用于测未认证权限 / 提交认证
--   5 管理员                               已认证、正常（ADMIN），用于审核校园认证
--   6 封禁用户                             已认证但账户封禁（status=0），用于测封禁权限
INSERT INTO user (id, nickname, avatar, role, verify_status, status, created_at) VALUES
  (1, '小林', '', 'USER', 2, 1, CURRENT_TIMESTAMP),
  (2, '王沐晨', '', 'USER', 2, 1, CURRENT_TIMESTAMP),
  (3, '周同学', '', 'USER', 2, 1, CURRENT_TIMESTAMP),
  (4, '新同学', '', 'USER', 0, 1, CURRENT_TIMESTAMP),
  (5, '管理员', '', 'ADMIN', 2, 1, CURRENT_TIMESTAMP),
  (6, '封禁用户', '', 'USER', 2, 0, CURRENT_TIMESTAMP),
  (7, '赵同学', '', 'USER', 2, 1, CURRENT_TIMESTAMP);

INSERT INTO user_profile (user_id, credit_score) VALUES
  (1, 100), (2, 100), (3, 100), (4, 100), (7, 100);

-- 食堂：101/102 启用，103 停用
INSERT INTO canteen (id, name, location, enabled) VALUES
  (101, '荔山食堂', '粤海校区', 1),
  (102, '欣园食堂', '粤海校区', 1),
  (103, '停用食堂', '', 0);

-- 窗口：201/202 荔山三楼，203 荔山二楼，204 欣园一楼，205 荔山三楼但已停用
INSERT INTO stall (id, canteen_id, name, floor_label, enabled) VALUES
  (201, 101, '香酥鸡腿窗口', '三楼', 1),
  (202, 101, '蜜汁烧腊窗口', '三楼', 1),
  (203, 101, '家常快餐窗口', '二楼', 1),
  (204, 102, '一楼快餐', '一楼', 1),
  (205, 101, '停用窗口', '三楼', 0);

-- 公共设施：301 荔山三楼楼梯口，302 荔山二楼饮水机，303 欣园一楼入口
INSERT INTO canteen_facility (id, canteen_id, floor_label, name, enabled) VALUES
  (301, 101, '三楼', '楼梯口', 1),
  (302, 101, '二楼', '饮水机', 1),
  (303, 102, '一楼', '入口', 1);

INSERT INTO dish (id,stall_id,name) VALUES (401,201,'香酥鸡腿饭'),(402,202,'蜜汁鸡翅'),(403,204,'番茄鸡蛋饭');
