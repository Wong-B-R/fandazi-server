# 第 3 周 · 张润琪 · 发起/取消饭局 交付说明与测试证据

## 1. 基线与范围

| 项 | 内容 |
| --- | --- |
| 分支 | `feature/zhangrunqi-party-api-v2` |
| 基点 | 郭锦旋 `4a5671a`（公共基座：Result / BizException / GlobalExceptionHandler / LoginInterceptor / JwtUtil / User / UserProfile / PermissionService） |
| 契约 | `openapi_20261203.json` → I09 `POST /api/parties`、I10 `POST /api/parties/{partyId}/cancel` |
| 库 | 官方 `v2.1.1-fixed.sql` + `v2.1.2-patch.sql`（MySQL 8.0.45，库名 `fandazi_v211`） |
| 本人负责 | Z01 新库适配、Z02 接统一权限、Z03 取消语义、Z04 删除旧退出入口 |

不改动任何公共文件（周星宇只在第 3 周文档中授权郭锦旋修改 Result / 异常 / 拦截器等），本分支只新增 `controller / service / mapper / entity / dto / vo` 下属于我自己的文件。

## 2. 改动清单

| 文件 | 作用 |
| --- | --- |
| `controller/PartyController.java` | 只暴露 2 个路由：`POST /api/parties`（201）、`POST /api/parties/{partyId}/cancel`（200）。**已无 DELETE 退出路由**（Z04） |
| `service/PartyService.java` | 接口：`create` / `cancel` |
| `service/PartyServiceImpl.java` | 全部业务：字段校验 → 权限 → 资料完整性 → 食堂可用性 → 事务写 party + user_party_record；取消走 `SELECT ... FOR UPDATE` |
| `service/PartyCodes.java` | 业务码：`VALIDATION_FAILED / CANTEEN_NOT_FOUND / PARTY_NOT_FOUND / PARTY_CANCELLED / PARTY_FINISHED / PROFILE_INCOMPLETE`（不动公共 `ErrorCode`） |
| `dto/CreatePartyRequest.java` | 入参全用 String/包装类型，绑定失败也不会冒 500，校验自己写 |
| `dto/PartyFieldError.java` | 契约要求的 `{field, reason, message}` |
| `dto/PartyCreateOutcome.java` | 把"校验错误"从异常里拿出来，返回 `data + errors`，Controller 拼 400 |
| `entity/Party.java` | `member_ids` 用 String 接 JSON 文本，避免 TypeHandler 干扰自写 SQL |
| `entity/UserPartyRecord.java` / `entity/Canteen.java` | 对应 `user_party_record` / `canteen` |
| `mapper/PartyMapper.java` | 含 `selectByIdForUpdate`（`FOR UPDATE`），取消时锁行 |
| `mapper/UserPartyRecordMapper.java` / `mapper/CanteenMapper.java` | 一人一局记录、食堂可用性查询 |
| `vo/PartyCreatedResult.java` `PartyOwnerView` `PartyMemberView` `PartyCancelResult` | I09/I10 响应体，字段名与契约一致（partyId/memberCount 均为字符串/数字按契约） |

删除项：旧实现的 `DELETE /api/parties/{partyId}/members/me`、`quitParty`、`PartyQuitResult` 全部不再存在（Z04）。

## 3. Z01~Z04 落点

- **Z01 新库适配**：`member_ids JSON`、`current_count = JSON_LENGTH(member_ids)`、`window_name` 可空、`pay_type` 无默认值显式写入、`cancelled_at` 与 `status` 联动、`taste_tags` 从 `user_profile` 读（不再有 `user_taste` 表）。
- **Z02 统一权限**：先 `PermissionService.requireEligible(userId)`（账户封禁/限制、认证未过 → 403 `PERMISSION_DENIED`），再查资料完整（昵称/学院/年级任一为空 → 403 `PROFILE_INCOMPLETE`）；取消只要求"认证通过 + 账户正常 + 是发起人"。
- **Z03 取消语义**：只写 `status=3`、`cancelled_at=NOW()`，**不动** `member_ids` / `current_count` / `user_party_record.left_at`；响应 `memberCount` 是取消前快照。重复取消 409 `PARTY_CANCELLED`，且不刷新 `cancelled_at`（更新补丁对象只带 id+status+cancelled_at）。
- **Z04 唯一退出入口**：本类无 DELETE 路由，`DELETE /api/parties/1/members/me` 实测 404 `NOT_FOUND`。

## 4. 实跑证据（本地 8081，库 `fandazi_v211`）

### 4.1 发起饭局 I09

| 用例 | 请求要点 | HTTP | code / 关键返回 |
| --- | --- | --- | --- |
| A1 正常发起 | canteenId=1, capacity=4, stallName 带空格, 不传 remark | **201** | `OK` + `"发布成功"`，partyId=1、memberCount=1、stallName 已 trim、remark=""、owner.tasteTags=["SPICY","LIGHT"] |
| A2 五字段同错 | 过去时间/非数字 canteenId/capacity=9/付款方式乱填/窗口 33 字 | 400 | `VALIDATION_FAILED` + 5 条 `{field,reason,message}`：NOT_FUTURE / INVALID_FORMAT / OUT_OF_RANGE / INVALID_ENUM / TOO_LONG |
| A3 空 body | `{}` | 400 | 4 条 REQUIRED（mealTime/canteenId/capacity/paymentMethod） |
| A4 无 token | — | 401 | `UNAUTHORIZED`「未登录」 |
| A5 食堂不存在 | canteenId=9999 | 404 | `CANTEEN_NOT_FOUND` |
| A6 食堂已停用 | canteenId=4(enabled=0) | 404 | `CANTEEN_NOT_FOUND` |
| A7 canteenId 19 位溢出 | 9999999999999999999 | 404 | `CANTEEN_NOT_FOUND`（不冒 500） |
| A8 校园认证审核中 | userId=3(verify_status=1) | 403 | `PERMISSION_DENIED`「校园认证审核中」 |
| A9 资料未填 | userId=4（学院/年级空） | 403 | `PROFILE_INCOMPLETE` |
| A10 账户封禁 | userId=5(status=0) | 403 | `PERMISSION_DENIED`「账户已被封禁」 |
| A11 账户受限 | userId=6(status=2) | 403 | `PERMISSION_DENIED`「账户已被限制」 |
| D1 不传 stallName/remark | capacity=2 | 201 | `stallName:null`、`remark:""`，落库 `window_name IS NULL` |
| D2 stallName 纯空白 + capacity=6 | "   " | 201 | `stallName:null`（空白当未填） |
| D3/D4 capacity 越界 | 1 / 7 | 400 | OUT_OF_RANGE「2~6」 |
| D5 remark 256 字 | — | 400 | TOO_LONG「最多 255 个字」 |

A1 落库核对（party 表）：

```
id=1 owner_id=1 meal_time=2026-12-10 12:00:00 canteen_id=1 window_name=三楼粤菜窗口
max_count=4 current_count=1 member_ids=[1] pay_type=1 status=1 cancelled_at=NULL
user_party_record: user_id=1 party_id=1 joined_at=2026-12-03 09:37:16 left_at=NULL
JSON_TYPE(member_ids)=ARRAY, JSON_LENGTH=1  -- 与 current_count 一致
```

### 4.2 取消饭局 I10

| 用例 | 请求 | HTTP | code / 关键返回 |
| --- | --- | --- | --- |
| B1 非发起人取消 | userId=2 取消 party 1 | 403 | `PERMISSION_DENIED`「只有认证通过且账户正常的发起人可取消」 |
| B2 发起人取消 | userId=1 | **200** | `OK` + `"饭局已取消，成员历史已保留"`，data=`{partyId:"1", status:"CANCELLED", memberCount:1}` |
| B3 重复取消 | 同一局再取消 | 409 | `PARTY_CANCELLED`「饭局已取消，请勿重复操作」；`cancelled_at` 两次完全相同（09:37:17） |
| B4 饭局不存在 | 999999 | 404 | `PARTY_NOT_FOUND` |
| B5 partyId 非数字 | abc | 404 | `PARTY_NOT_FOUND`「饭局ID格式非法或不存在」 |
| B6 partyId 19 位溢出 | 9999999999999999999 | 404 | 同上（不冒 500） |
| B7 未认证用户取消 | userId=3 | 403 | `PERMISSION_DENIED`「校园认证审核中」 |
| C1 已过开餐时间 | meal_time 已过期 | 409 | `PARTY_FINISHED`「饭局已结束，无法取消」 |
| F1 两人局取消 | member_ids=[1,2], current_count=2 | 200 | `memberCount:2`；取消后 `member_ids=[1,2]`、`current_count=2`、两条 `left_at` 仍为 NULL |

B2 后库内状态：

```
id=1 status=3 cancelled_at=2026-12-03 09:37:17 current_count=1 member_ids=[1]
user_party_record: user_id=1 party_id=1 left_at=NULL     -- 历史保留，未被写成退出
```

## 5. 复跑方法

```powershell
# 1) 建库（官方基线，不是兼容版）
mysql -u root -p fandazi_v211 < v2.1.1-fixed.sql
mysql -u root -p fandazi_v211 < v2.1.2-patch.sql   # 注意剔除文件开头的 USE fandazi;

# 2) 配置 src/main/resources/application-local.yml：库 fandazi_v211、端口 8081
# 3) 启动
$env:JAVA_HOME="C:\Program Files\Java\jdk-24"; .\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
# 4) 取 token（郭的 DevController，白名单内）
curl "http://localhost:8081/api/dev/token?userId=1"
# 5) 发起
curl -X POST http://localhost:8081/api/parties -H "Authorization: Bearer $token" -H "Content-Type: application/json" `
  -d '{"mealTime":"2026-12-10T12:00:00+08:00","canteenId":"1","capacity":4,"paymentMethod":"AA","stallName":"三楼粤菜窗口"}'
# 6) 取消
curl -X POST http://localhost:8081/api/parties/1/cancel -H "Authorization: Bearer $token"
```

## 6. 需要组内确认的 3 个口径

1. `PROFILE_INCOMPLETE` 与 `PERMISSION_DENIED` 的判定顺序：当前实现是"账户/认证优先，资料其次"。若统一为资料优先，改 `PartyServiceImpl#create` 两段判断顺序即可。
2. `mealTime` 我做了宽松解析：带偏移的 ISO 优先，也接受 `yyyy-MM-dd HH:mm:ss`（按服务器时区补齐偏移）。若要求只收带偏移格式，在解析处改成严格 `OffsetDateTime.parse`。
3. `stallName`/`remark` 传空串或纯空白按"未填"处理（stallName 落 NULL、remark 落 ""）。若要求保留空串原样，去掉 trim 后的空判断即可。
