-- Local integration fixtures only. Not a production migration.
INSERT INTO user (id,openid,nickname,college,grade,campus_email,verified,status,verify_status) VALUES
(1,'integration_owner','发起同学','计算机与软件学院','2024','owner.integration@email.szu.edu.cn',1,1,2),
(2,'integration_member','参加同学','计算机与软件学院','2024','member.integration@email.szu.edu.cn',1,1,2),
(3,'integration_other','另一位同学','计算机与软件学院','2024','other.integration@email.szu.edu.cn',1,1,2),
(4,'integration_new','待认证同学','','',NULL,0,1,0);
INSERT INTO user_profile (user_id,taste_tags) VALUES (1,JSON_ARRAY('LIGHT')),(2,JSON_ARRAY('SPICY')),(3,JSON_ARRAY('HALAL')),(4,JSON_ARRAY());
INSERT INTO canteen (id,name,location,enabled) VALUES (1,'荔山餐厅','粤海校区',1),(2,'实验餐厅','粤海校区',1),(3,'欣园餐厅','丽湖校区',1),(4,'停用食堂','测试',0);
INSERT INTO stall (id,canteen_id,name) VALUES (11,1,'三楼粤菜窗口'),(12,1,'粉面窗口'),(21,2,'自选窗口'),(31,3,'清真窗口');
INSERT INTO dish (id,stall_id,name,is_signature) VALUES (111,11,'白切鸡',1),(112,11,'例汤',0),(121,12,'牛肉面',1),(211,21,'小炒肉',1),(311,31,'牛肉饭',1);
INSERT INTO party (id,owner_id,meal_time,canteen_id,window_name,max_count,current_count,member_ids,pay_type,remark,status) VALUES
(101,1,DATE_ADD(NOW(),INTERVAL 1 DAY),1,'三楼粤菜窗口',4,1,'[1]',1,'一起吃午饭',1),
(102,3,DATE_ADD(NOW(),INTERVAL 2 DAY),2,'自选窗口',2,1,'[3]',2,'还剩最后一席',1);
INSERT INTO user_party_record (user_id,party_id) VALUES (1,101),(3,102);
