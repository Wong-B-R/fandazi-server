-- 饭搭子 · 集合助手版 2026-12-14 · PowerDesigner 逆向建模脚本
-- 选择 Using script files 导入一个新的物理数据模型（PDM）。
-- 仅用于建模和评审。主键、唯一键和外键写在 CREATE TABLE 内。
-- 为兼容旧版 MySQL 建模模板，状态枚举和部分派生值以列注释表示。
-- 实际部署前需要核对历史数据、校验规则和数据库版本。
-- 兼容 MySQL 5.0 建模模板的表选项，目标运行库引擎为 InnoDB。
-- 管理端口径：审核菜品评价、上传食堂封面、审核校园认证。
-- 沿用原有复合主键及复合唯一键。历史违规字段保留原样。
-- 旧字典如果已落库，食堂和窗口分别沿用各自的 code 作为 id。
-- 新窗口须填写楼层。楼层未知的历史窗口仍可留空，待核实后补录。

-- 关系基数（每条按「父表［每条子记录可对应的父记录数］—［每条父记录可对应的子记录数］子表」读取）
-- fk_profile_user          user [1] —— [0..1] user_profile              信用档案
-- fk_cert_applicant        user [1] —— [0..N] campus_verification_request   申请人
-- fk_cert_reviewer         user [0..1] —— [0..N] campus_verification_request 审核管理员
-- fk_canteen_cover_admin   user [0..1] —— [0..N] canteen                 封面最后修改人
-- fk_stall_canteen         canteen [1] —— [0..N] stall                   所属食堂
-- fk_party_owner           user [1] —— [0..N] party                     发起人
-- fk_party_canteen         canteen [1] —— [0..N] party                   举办食堂
-- fk_party_window_party    party [1] —— [0..N] party_window             候选窗口所属饭局
-- fk_party_window_stall    stall [1] —— [0..N] party_window             候选窗口
-- fk_party_window_user     user [0..1] —— [0..N] party_window           窗口添加人
-- fk_member_user           user [1] —— [0..N] user_party_record         参加人
-- fk_member_party          party [1] —— [0..N] user_party_record        参加的饭局
-- fk_member_party_window   party_window [0..1] —— [0..N] user_party_record 本局所选窗口（复合外键）
-- fk_notice_recipient      user [1] —— [0..N] system_notification        收件人
-- fk_notice_actor          user [0..1] —— [0..N] system_notification     触发人
-- fk_notice_party          party [0..1] —— [0..N] system_notification    饭局通知来源
-- fk_notice_cert           campus_verification_request [0..1] —— [0..N] system_notification 认证通知来源
-- fk_dish_stall            stall [1] —— [0..N] dish                      菜品所属窗口
-- fk_review_dish           dish [1] —— [0..N] dish_review                被评价菜品
-- fk_review_author         user [1] —— [0..N] dish_review                评价作者
-- fk_review_party          party [0..1] —— [0..N] dish_review             饭局评价来源
-- fk_review_admin          user [0..1] —— [0..N] dish_review             评价审核人
-- fk_review_image_review   dish_review [1] —— [0..N] dish_review_image    评价附图（每版最多三张）
-- fk_review_request_user   user [1] —— [0..N] dish_review_request         请求提交人
-- fk_review_request_review dish_review [1] —— [0..N] dish_review_request  评价提交回执
-- 上述为外键允许的基数。发起饭局时，服务端同事务写入初始候选窗口和发起人的参与记录。

-- 集合助手新增关系，左侧为父实体，右侧为子实体，括号内是每条对方记录可关联的数量。
-- canteen [1] —— [0..N] canteen_facility
-- party [1] —— [0..N] party_location，每局最多一个约定点，新局必须有一个
-- stall [0..1] —— [0..N] party_location，与公共设施二选一
-- canteen_facility [0..1] —— [0..N] party_location
-- user_party_record [1] —— [0..N] party_location，约定点由发起人创建
-- user_party_record [1] —— [0..N] party_message，每条消息通过参与人归属唯一饭局
-- party_location [0..1] —— [0..1] party_message，只有分享位置的消息引用位置
-- party [1] —— [0..1] party_seat_pin，操作者必须是本局发起人
-- party_message [1] —— [0..1] party_seat_pin，必须是同局位置消息
-- 该模型只使用一个关系库，饭局即会话。全部新增业务规则见文件末尾。

CREATE TABLE user (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户编号',
  phone_lookup_hash BINARY(32) NULL COMMENT '已验证手机号的密钥摘要',
  phone_last4 CHAR(4) NULL COMMENT '手机号后四位',
  phone_verified_at DATETIME NULL COMMENT '手机号验证时间',
  openid VARCHAR(64) NULL COMMENT '旧账号标识',
  nickname VARCHAR(32) NOT NULL DEFAULT '' COMMENT '昵称',
  avatar VARCHAR(255) NOT NULL DEFAULT '' COMMENT '头像',
  role VARCHAR(16) NOT NULL DEFAULT 'USER' COMMENT 'USER普通用户或ADMIN管理员，由后端授权',
  verify_status TINYINT NOT NULL DEFAULT 0 COMMENT '校园认证 0未认证 1待审 2通过 3驳回',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '账户状态 1正常 2受限 0封禁',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_phone (phone_lookup_hash),
  UNIQUE KEY uk_user_openid (openid)
) COMMENT = '用户与管理员';

CREATE TABLE user_profile (
  user_id BIGINT NOT NULL COMMENT '用户编号',
  credit_score INT NOT NULL DEFAULT 100 COMMENT '信用分',
  violation_records LONGTEXT NULL COMMENT '旧违规记录，JSON格式',
  PRIMARY KEY (user_id),
  CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES user (id)
) COMMENT = '用户信用';

CREATE TABLE campus_verification_request (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '申请编号',
  user_id BIGINT NOT NULL COMMENT '申请人',
  document_type VARCHAR(16) NOT NULL COMMENT 'STUDENT_ID学生证或CAMPUS_CARD校园卡',
  school_name VARCHAR(64) NOT NULL COMMENT '学校',
  document_object_key VARCHAR(512) NOT NULL COMMENT '私有证件图片对象键',
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待审 APPROVED通过 REJECTED驳回',
  submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  reviewed_by BIGINT NULL COMMENT '审核管理员',
  reviewed_at DATETIME NULL COMMENT '审核时间',
  pending_guard TINYINT NULL DEFAULT 1 COMMENT '待审取1，审核完成取空，与状态同事务更新',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cert_user_pending (user_id, pending_guard),
  KEY idx_cert_queue (status, submitted_at, id),
  KEY idx_cert_user_time (user_id, submitted_at, id),
  CONSTRAINT fk_cert_applicant FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_cert_reviewer FOREIGN KEY (reviewed_by) REFERENCES user (id)
) COMMENT = '校园认证申请及审核';

CREATE TABLE canteen (
  id BIGINT NOT NULL COMMENT '食堂编号，沿用原食堂编码',
  name VARCHAR(32) NOT NULL COMMENT '食堂名称',
  location VARCHAR(64) NOT NULL DEFAULT '' COMMENT '食堂位置',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  cover_image_key VARCHAR(512) NULL COMMENT '食堂封面对象键',
  cover_updated_by BIGINT NULL COMMENT '最后一次上传或替换封面的管理员',
  cover_updated_at DATETIME NULL COMMENT '食堂封面更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_canteen_name (name),
  CONSTRAINT fk_canteen_cover_admin FOREIGN KEY (cover_updated_by) REFERENCES user (id)
) COMMENT = '食堂及管理员上传的封面';

CREATE TABLE stall (
  id BIGINT NOT NULL COMMENT '窗口编号，沿用原窗口编码',
  canteen_id BIGINT NOT NULL COMMENT '所属食堂编号',
  name VARCHAR(32) NOT NULL COMMENT '窗口名称',
  floor_label VARCHAR(8) NULL COMMENT '楼层，新窗口必填，旧窗口可空',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  PRIMARY KEY (id),
  UNIQUE KEY uk_stall_canteen_floor_name (canteen_id, floor_label, name),
  UNIQUE KEY uk_stall_floor_ref (canteen_id, floor_label, id),
  KEY idx_stall_canteen_enabled (canteen_id, enabled, id),
  CONSTRAINT fk_stall_canteen FOREIGN KEY (canteen_id) REFERENCES canteen (id)
) COMMENT = '食堂窗口';

CREATE TABLE party (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '饭局编号',
  owner_id BIGINT NOT NULL COMMENT '发起人',
  title VARCHAR(24) NOT NULL COMMENT '饭局名称',
  meal_time DATETIME NOT NULL COMMENT '开饭时间',
  canteen_id BIGINT NOT NULL COMMENT '举办食堂编号',
  gathering_point VARCHAR(40) NULL COMMENT '仅兼容历史集合点，新局从party_location读取',
  sign_food_code VARCHAR(24) NULL COMMENT '集合牌图案及队名代码，旧局可空',
  sign_no CHAR(3) NULL COMMENT '三位数字保留前导零，同局共用',
  sign_active TINYINT NULL COMMENT '有效牌取1，取消或结束置空并释放编号',
  chat_last_seq BIGINT NOT NULL DEFAULT 0 COMMENT '本局已提交的最大连续消息序号',
  max_count TINYINT UNSIGNED NOT NULL COMMENT '含发起人的人数上限，2至6',
  remark VARCHAR(255) NULL COMMENT '备注',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1报名中 2满员 3取消 4结束',
  cancelled_at DATETIME NULL COMMENT '取消时间',
  finished_at DATETIME NULL COMMENT '结束时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_party_active_sign (canteen_id, sign_no, sign_active),
  UNIQUE KEY uk_party_hall (id, canteen_id),
  UNIQUE KEY uk_party_host (id, owner_id),
  KEY idx_party_owner_time (owner_id, created_at, id),
  KEY idx_party_canteen_time (canteen_id, status, meal_time, id),
  KEY idx_party_created (created_at, id),
  CONSTRAINT fk_party_owner FOREIGN KEY (owner_id) REFERENCES user (id),
  CONSTRAINT fk_party_canteen FOREIGN KEY (canteen_id) REFERENCES canteen (id)
) COMMENT = '饭局';

CREATE TABLE party_window (
  party_id BIGINT NOT NULL COMMENT '饭局编号',
  stall_id BIGINT NOT NULL COMMENT '候选窗口编号',
  added_by_user_id BIGINT NULL COMMENT '添加人，旧记录可空',
  added_at DATETIME NULL COMMENT '添加时间',
  PRIMARY KEY (party_id, stall_id),
  KEY idx_party_window_stall (stall_id, party_id),
  CONSTRAINT fk_party_window_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_party_window_stall FOREIGN KEY (stall_id) REFERENCES stall (id),
  CONSTRAINT fk_party_window_user FOREIGN KEY (added_by_user_id) REFERENCES user (id)
) COMMENT = '饭局候选窗口';

CREATE TABLE user_party_record (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '参与记录编号',
  user_id BIGINT NOT NULL COMMENT '参加人',
  party_id BIGINT NOT NULL COMMENT '饭局编号',
  selected_stall_id BIGINT NULL COMMENT '所选窗口，旧记录可空',
  joined_at DATETIME NOT NULL COMMENT '本次加入时间',
  left_at DATETIME NULL COMMENT '本次退出时间，空表示未退出',
  chat_join_seq BIGINT NOT NULL DEFAULT 0 COMMENT '加入时本局最新序号，仅可读其后消息',
  last_read_seq BIGINT NOT NULL DEFAULT 0 COMMENT '本轮连续已读序号，初值同加入序号',
  membership_version BIGINT NOT NULL DEFAULT 1 COMMENT '重新加入时递增',
  last_exit_at DATETIME NULL COMMENT '最近一次退出时间',
  last_exit_kind VARCHAR(12) NULL COMMENT 'EARLY提前或LATE临近',
  departed_at DATETIME NULL COMMENT '点击我出发了的时间',
  arrived_at DATETIME NULL COMMENT '点击我到了的时间',
  reminder_minutes TINYINT UNSIGNED NULL COMMENT '空未设置，0不提醒，10或30分钟',
  reminder_config_version BIGINT NOT NULL DEFAULT 0 COMMENT '有效提醒设置版本',
  PRIMARY KEY (id),
  UNIQUE KEY uk_member_user_party (user_id, party_id),
  KEY idx_member_party_active (party_id, left_at),
  KEY idx_member_user_time (user_id, joined_at, id),
  KEY idx_member_selected_stall (party_id, selected_stall_id),
  CONSTRAINT fk_member_user FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_member_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_member_party_window FOREIGN KEY (party_id, selected_stall_id) REFERENCES party_window (party_id, stall_id)
) COMMENT = '参与记录、出发到场与提醒设置';

CREATE TABLE system_notification (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '通知编号',
  recipient_id BIGINT NOT NULL COMMENT '接收人',
  actor_id BIGINT NULL COMMENT '触发用户',
  party_id BIGINT NULL COMMENT '饭局通知关联的饭局',
  verification_request_id BIGINT NULL COMMENT '认证通知关联的申请',
  type VARCHAR(24) NOT NULL COMMENT '加入、退出、取消、站内开饭提醒或认证结果',
  event_key VARCHAR(128) NOT NULL COMMENT '事件去重键，开饭提醒含参与轮次和配置版本',
  title VARCHAR(120) NOT NULL COMMENT '通知标题',
  body VARCHAR(512) NOT NULL COMMENT '通知正文',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '通知时间',
  read_at DATETIME NULL COMMENT '首次已读时间',
  popup_handled_at DATETIME NULL COMMENT '开饭弹窗处理时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_notice_event (recipient_id, event_key),
  KEY idx_notice_timeline (recipient_id, created_at, id),
  KEY idx_notice_unread (recipient_id, read_at),
  CONSTRAINT fk_notice_recipient FOREIGN KEY (recipient_id) REFERENCES user (id),
  CONSTRAINT fk_notice_actor FOREIGN KEY (actor_id) REFERENCES user (id),
  CONSTRAINT fk_notice_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_notice_cert FOREIGN KEY (verification_request_id) REFERENCES campus_verification_request (id)
) COMMENT = '站内通知及开饭弹窗';

CREATE TABLE dish (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '菜品编号',
  stall_id BIGINT NOT NULL COMMENT '所属窗口编号',
  name VARCHAR(32) NOT NULL COMMENT '菜品名称',
  is_signature TINYINT NOT NULL DEFAULT 0 COMMENT '是否招牌菜',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否上架',
  cover_image_key VARCHAR(512) NULL COMMENT '已有菜品封面对象键，可留空显示占位',
  PRIMARY KEY (id),
  KEY idx_dish_stall (stall_id, enabled, id),
  CONSTRAINT fk_dish_stall FOREIGN KEY (stall_id) REFERENCES stall (id)
) COMMENT = '菜品';

CREATE TABLE dish_review (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '评价编号',
  dish_id BIGINT NOT NULL COMMENT '菜品',
  user_id BIGINT NOT NULL COMMENT '评价人',
  party_id BIGINT NULL COMMENT '饭局评价的来源饭局',
  origin VARCHAR(16) NOT NULL COMMENT 'DIRECT直接 PARTY饭局 LEGACY历史未知',
  context_key BIGINT NULL COMMENT '直接取0，饭局取饭局ID，历史未知取空',
  live_marker TINYINT NULL DEFAULT 1 COMMENT '有效记录取1，软删除取空',
  rating TINYINT UNSIGNED NOT NULL COMMENT '1至5星',
  comment VARCHAR(200) NULL COMMENT '短评',
  revision BIGINT NOT NULL DEFAULT 1 COMMENT '每次有效编辑递增',
  audit_status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING待审 APPROVED通过 REJECTED驳回 HIDDEN隐藏',
  audit_trace_id VARBINARY(128) NULL COMMENT '可选审核回执',
  reviewed_by BIGINT NULL COMMENT '审核当前版本的管理员',
  reviewed_at DATETIME NULL COMMENT '当前版本审核时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次提交时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次作者提交时间',
  deleted_at DATETIME NULL COMMENT '软删除时间',
  PRIMARY KEY (id),
  KEY idx_review_context (user_id, dish_id, context_key, live_marker),
  UNIQUE KEY uk_review_audit_trace (audit_trace_id),
  KEY idx_review_public (dish_id, audit_status, deleted_at, updated_at, id),
  KEY idx_review_public_rating (dish_id, audit_status, deleted_at, rating, updated_at, id),
  KEY idx_review_queue (audit_status, updated_at, id),
  KEY idx_review_author (user_id, deleted_at, updated_at, id),
  CONSTRAINT fk_review_dish FOREIGN KEY (dish_id) REFERENCES dish (id),
  CONSTRAINT fk_review_author FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_review_party FOREIGN KEY (party_id) REFERENCES party (id),
  CONSTRAINT fk_review_admin FOREIGN KEY (reviewed_by) REFERENCES user (id)
) COMMENT = '菜品评价及管理员审核';

CREATE TABLE dish_review_image (
  review_id BIGINT NOT NULL COMMENT '评价编号',
  review_revision BIGINT NOT NULL COMMENT '评价版本',
  position TINYINT UNSIGNED NOT NULL COMMENT '图片顺序，1至3',
  object_key VARCHAR(512) NOT NULL COMMENT '图片对象键',
  media_audit_status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '图片审核状态',
  audit_trace_id VARBINARY(128) NULL COMMENT '可选图片审核回执',
  PRIMARY KEY (review_id, review_revision, position),
  UNIQUE KEY uk_review_image_trace (audit_trace_id),
  CONSTRAINT fk_review_image_review FOREIGN KEY (review_id) REFERENCES dish_review (id)
) COMMENT = '评价附图';

CREATE TABLE dish_review_request (
  user_id BIGINT NOT NULL COMMENT '提交人',
  request_id VARBINARY(64) NOT NULL COMMENT '客户端请求编号',
  review_id BIGINT NOT NULL COMMENT '受理的评价',
  review_revision BIGINT NOT NULL COMMENT '受理的评价版本',
  payload_hash BINARY(32) NOT NULL COMMENT '提交内容摘要',
  accepted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '受理时间',
  PRIMARY KEY (user_id, request_id),
  KEY idx_review_request_revision (review_id, review_revision),
  CONSTRAINT fk_review_request_user FOREIGN KEY (user_id) REFERENCES user (id),
  CONSTRAINT fk_review_request_review FOREIGN KEY (review_id) REFERENCES dish_review (id)
) COMMENT = '评价提交去重回执';

-- 05、170、181 依据食堂和楼层筛选公共参照物。窗口继续引用 stall。
CREATE TABLE canteen_facility (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '设施编号',
  canteen_id BIGINT NOT NULL COMMENT '所属食堂',
  floor_label VARCHAR(8) NOT NULL COMMENT '楼层，与窗口使用相同编码',
  name VARCHAR(40) NOT NULL COMMENT '可辨认名称，例如东侧楼梯口或餐盘回收处',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '停用后不再供新位置选择',
  PRIMARY KEY (id),
  UNIQUE KEY uk_facility_floor_name (canteen_id, floor_label, name),
  UNIQUE KEY uk_facility_floor_ref (canteen_id, floor_label, id),
  KEY idx_facility_select (canteen_id, floor_label, enabled, id),
  CONSTRAINT fk_facility_hall FOREIGN KEY (canteen_id) REFERENCES canteen (id)
) COMMENT = '食堂公共设施';

-- 约定点和分享点共用结构。每次重新分享写入新快照，不覆盖历史卡片。
CREATE TABLE party_location (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '位置快照编号',
  party_id BIGINT NOT NULL COMMENT '所属饭局',
  canteen_id BIGINT NOT NULL COMMENT '受饭局复合外键限制',
  author_id BIGINT NOT NULL COMMENT '选择位置的成员',
  agreed_marker TINYINT NULL COMMENT '约定点取1，成员分享取NULL',
  floor_label VARCHAR(8) NOT NULL COMMENT '参照物所在楼层',
  stall_id BIGINT NULL COMMENT '餐饮窗口，与设施二选一',
  facility_id BIGINT NULL COMMENT '公共设施，与窗口二选一',
  anchor_name VARCHAR(40) NOT NULL COMMENT '选定时参照物名称快照，由服务端填写',
  direction_code VARCHAR(16) NULL COMMENT '面向参照物的方向，如LEFT、FRONT、RIGHT、OPPOSITE',
  distance_code VARCHAR(12) NULL COMMENT 'NEAR、M5、M10、M15、M20、UNKNOWN，空为未选择',
  by_window TINYINT NOT NULL DEFAULT 0 COMMENT '靠窗',
  by_wall TINYINT NOT NULL DEFAULT 0 COMMENT '靠墙',
  by_aisle TINYINT NOT NULL DEFAULT 0 COMMENT '靠过道',
  table_kind VARCHAR(12) NULL COMMENT 'LONG长桌、FOUR四人桌、SIX六人桌',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '快照创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_location_agreed (party_id, agreed_marker),
  UNIQUE KEY uk_location_source (party_id, author_id, id),
  KEY idx_location_hall (party_id, canteen_id),
  KEY idx_location_stall (canteen_id, floor_label, stall_id),
  KEY idx_location_facility (canteen_id, floor_label, facility_id),
  CONSTRAINT fk_location_party FOREIGN KEY (party_id, canteen_id) REFERENCES party (id, canteen_id),
  CONSTRAINT fk_location_author FOREIGN KEY (author_id, party_id) REFERENCES user_party_record (user_id, party_id),
  CONSTRAINT fk_location_stall FOREIGN KEY (canteen_id, floor_label, stall_id) REFERENCES stall (canteen_id, floor_label, id),
  CONSTRAINT fk_location_facility FOREIGN KEY (canteen_id, floor_label, facility_id) REFERENCES canteen_facility (canteen_id, floor_label, id)
) COMMENT = '约定集合点及成员位置快照';

-- 12、119、141至144、157。无任意正文，短句版本随发布包维护。
CREATE TABLE party_message (
  party_id BIGINT NOT NULL COMMENT '饭局即会话',
  seq BIGINT NOT NULL COMMENT '本局连续消息序号，从1开始',
  sender_id BIGINT NOT NULL COMMENT '本局成员',
  membership_version BIGINT NOT NULL COMMENT '发送时参与轮次快照，重入不改旧消息',
  client_msg_id VARBINARY(64) NOT NULL COMMENT '客户端请求编号，重试复用',
  payload_hash BINARY(32) NOT NULL COMMENT '规范化请求内容摘要，防止同号异参',
  message_kind VARCHAR(16) NOT NULL COMMENT 'QUICK短句、LATE迟到、LOCATION位置、DEPART出发、ARRIVE到达',
  phrase_code VARCHAR(40) NULL COMMENT '固定短句编码，含请求展示集合牌',
  phrase_version SMALLINT NOT NULL DEFAULT 1 COMMENT '展示旧消息时使用原版本词库',
  late_minutes TINYINT UNSIGNED NULL COMMENT '仅迟到使用，3、5、10、15、20、30',
  location_id BIGINT NULL COMMENT '仅位置消息引用分享点',
  sent_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '服务端受理时间',
  PRIMARY KEY (party_id, seq),
  UNIQUE KEY uk_msg_retry (party_id, sender_id, membership_version, client_msg_id),
  UNIQUE KEY uk_msg_location (party_id, location_id),
  KEY idx_msg_sender (sender_id, party_id),
  KEY idx_msg_source (party_id, sender_id, location_id),
  KEY idx_msg_recent (sent_at, party_id, seq),
  CONSTRAINT fk_msg_member FOREIGN KEY (sender_id, party_id) REFERENCES user_party_record (user_id, party_id),
  CONSTRAINT fk_msg_location FOREIGN KEY (party_id, sender_id, location_id) REFERENCES party_location (party_id, author_id, id)
) COMMENT = '饭局快捷群聊消息';

-- 152至155。无记录表示尚未置顶。只保存当前指针，分享人和分享时间取原消息。
CREATE TABLE party_seat_pin (
  party_id BIGINT NOT NULL COMMENT '每场饭局至多一条当前座位',
  location_id BIGINT NOT NULL COMMENT '必须已在本局群聊分享',
  pinned_by BIGINT NOT NULL COMMENT '必须等于该局发起人',
  pinned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '确认置顶的时间',
  PRIMARY KEY (party_id),
  KEY idx_pin_host (party_id, pinned_by),
  KEY idx_pin_message (party_id, location_id),
  CONSTRAINT fk_pin_host FOREIGN KEY (party_id, pinned_by) REFERENCES party (id, owner_id),
  CONSTRAINT fk_pin_message FOREIGN KEY (party_id, location_id) REFERENCES party_message (party_id, location_id)
) COMMENT = '发起人确认的最新座位';

-- 服务端事务约束，供逆向建模评审。旧版 MySQL 模板不依赖 CHECK。
-- 1. 发布依次写饭局、发起人参与记录、计划窗口、唯一约定点，任一步失败整体回滚。
-- 2. 同食堂所有有效饭局编号不重，编号为000至999。新局图案和编号必填，冲突重试，耗尽不重复分配。
--    取消或结束同事务清空 sign_active。仅当前成员可展示，号码不是访问凭证。
-- 3. 参照物必须二选一且启用，楼层不可缺失。约定点只能由发起人创建，分享点标记必须为空。
--    枚举与位置标签按客户端选项校验，不收自由文本。改选用餐窗口不影响集合参照物。
-- 4. 发送时锁定饭局、参与记录，检查状态、当前轮次及未退出。相同请求同摘要返回原序号，异参拒绝。
--    QUICK只填短句编码，LATE只填合法分钟，LOCATION只填位置，出发及到达均不附加参数。
--    快捷码取自版本化白名单，五类分别为常用、集合、排队、找座、回应，历史版本保留。
--    在同一事务分配下一序号、保存消息及对应位置或到场状态，并推进 chat_last_seq。
--    允许直接到达，禁止到达后退回出发。同轮重复报到不新增消息。确认提交后才返回成功。
-- 5. 原子更新置顶指针，不修改约定点。成员分享不自动置顶。置顶失败保留原座位。
-- 6. 重入时递增参与版本，两游标重置为本局末序号，清空出发到达与旧提醒，更新提醒配置版本。
--    读取范围为 seq 大于 chat_join_seq。只按连续读到的序号单调推进游标，不超过本局末序号。
--    未读数按游标之后的他人消息计算。按本局主键翻页补拉，发送失败复用请求号重试。
-- 7. 取消立即关闭，正常结束仅允许未退出成员回看至 finished_at 后24小时，过期不等于物理删除。
--    开饭提醒仅站内，事件键含饭局、参与版本和提醒配置版本。投递失败可重扫，到期重验，按收件人和事件键去重。
-- 8. 旧库若已有自由群聊，保留旧存储只读，另定历史映射、游标及未完成投递的切换方案，禁止丢弃在途消息。
--    历史集合点无法可靠拆分时保留原文，旧局未分牌前不展示。先核对楼层、参照物及生效范围再迁移。

CREATE TABLE food_image (
  object_key VARCHAR(64) PRIMARY KEY,
  owner_id BIGINT NOT NULL,
  purpose VARCHAR(12) NOT NULL,
  mime VARCHAR(16) NOT NULL,
  content MEDIUMBLOB NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_food_image_owner FOREIGN KEY(owner_id) REFERENCES user(id)
);
