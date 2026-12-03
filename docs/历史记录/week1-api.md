# 第 3 周接口基线（用户与认证 / 食堂）

> 第 3 周起以 `openapi_20261203.json`（Apifox 项目 `9067214`）为准。
> 本文件只同步郭锦旋负责的用户、认证、资料、口味与食堂查询；旧路径和旧字段已废弃。
> 转盘、饭局接口分别由周星宇、张润琪/蔡鑫负责，以契约为准。

## 统一返回

```json
{ "code": "OK", "message": "ok", "data": {}, "traceId": "..." }
```

- 成功：`code === "OK"`，HTTP 200
- 失败：真实 HTTP 状态；`data` 为 `null`
- 参数错误：`data.errors` 一次列出全部字段错误
- 响应头同时返回 `X-Trace-Id`
- 除登录、探活外，请求头都要带 `Authorization: Bearer <token>`

字段错误：

```json
{
  "code": "VALIDATION_FAILED",
  "message": "请求参数不合法",
  "data": {
    "errors": [
      { "field": "grade", "reason": "INVALID_FORMAT", "message": "年级必须为 4 位数字" }
    ]
  },
  "traceId": "..."
}
```

### 错误码全集

| 码 | HTTP | 什么时候 |
|---|---|---|
| `UNAUTHORIZED` | 401 | 无 token / 失效 |
| `VALIDATION_FAILED` | 400 | 参数错误，`data.errors[]` |
| `PERMISSION_DENIED` | 403 | 未认证 / 账户异常 |
| `PROFILE_INCOMPLETE` | 403 | 昵称/学院/年级未完善 |
| `PARTY_NOT_FOUND` | 404 | 饭局不存在或 ID 非法 |
| `CANTEEN_NOT_FOUND` | 404 | 食堂不存在或已停用 |
| `ALREADY_JOINED` | 409 | 已在 `member_ids` 里 |
| `PARTY_FULL` | 409 | 人数已满 |
| `PARTY_CANCELLED` | 409 | 已取消 |
| `PARTY_FINISHED` | 409 | 已结束，或已过 `meal_time` |
| `NOT_PARTY_MEMBER` | 403 | 退出时已不在局中 |
| `OWNER_CANNOT_QUIT` | 403 | 发起人想退出 |
| `CAMPUS_EMAIL_IN_USE` | 409 | 邮箱已被其他账号认证 |
| `ALREADY_VERIFIED` | 409 | 已认证但邮箱不同 |
| `EMAIL_CODE_RATE_LIMITED` | 429 | 60 秒冷却内重复发码 |
| `VERIFY_ATTEMPTS_EXCEEDED` | 429 | 同一码尝试超 5 次 |
| `VERIFY_CODE_EXPIRED` | 400 | 300 秒过期 |
| `VERIFY_CODE_INVALID` | 400 | 验证码错误 |
| `INVALID_WECHAT_CODE` | 400 | 微信 code 无效 |
| `INTERNAL_ERROR` | 500 | 服务端错误 |
| `SPIN_LIMIT_REACHED` | 429 | 转盘每日 15 次用尽 |
| `SPIN_NO_CANDIDATE` | 409 | 转盘无候选 |

---

## 用户与认证

### POST `/api/auth/wechat/login`

旧别名 `POST /api/auth/wx-login` 仍可用。不需要登录。

请求：

```json
{
  "code": "wx.login 拿到的 code",
  "nickname": "可选，去首尾空白后 1～32 字",
  "avatarUrl": "可选，最多 255 字",
  "college": "可选，去首尾空白后 1～32 字",
  "grade": "可选，去首尾空白后 4 位数字"
}
```

成功 `data`：

```json
{
  "token": "jwt 字符串",
  "tokenType": "Bearer",
  "expiresIn": 604800,
  "userId": "1",
  "profileCompleted": true,
  "identity": {
    "userId": "1",
    "nickname": "小王",
    "verifyStatus": "UNVERIFIED",
    "accountStatus": "NORMAL",
    "campusEmail": null,
    "college": "计算机与软件学院",
    "grade": "2024",
    "tasteTags": [],
    "profileCompleted": true
  }
}
```

- 首次登录同一事务创建 `user` + `user_profile`
- 已存在用户只补交缺失字段，不覆盖已有非空资料
- 账户异常返回 403 `PERMISSION_DENIED`

### POST `/api/me/campus-email/code`

需要登录。

```json
{ "email": "学号@email.szu.edu.cn" }
```

成功 `data`：

```json
{ "email": "学号@email.szu.edu.cn", "expiresIn": 300, "cooldownSeconds": 60 }
```

- 只接受 `@email.szu.edu.cn`
- 验证码 6 位，Redis 保存 300 秒；同一用户 60 秒冷却
- 新码覆盖旧码，并重置该邮箱的尝试次数
- 已认证：409 `ALREADY_VERIFIED`
- 邮箱已被其他账号认证：409 `CAMPUS_EMAIL_IN_USE`
- 冷却内重复发码：429 `EMAIL_CODE_RATE_LIMITED`
- 本地未配置 SMTP 时，验证码打印在后端 WARN 日志；非 local 未配置 SMTP 返回 500

### POST `/api/me/campus-email/verify`

需要登录。

```json
{ "email": "学号@email.szu.edu.cn", "code": "123456" }
```

成功 `data`：

```json
{ "verifyStatus": "APPROVED", "campusEmail": "学号@email.szu.edu.cn" }
```

- 验证成功写 `campus_email`、`verified=1`、`verify_status=2`
- 先提交数据库，成功后再清 Redis；Redis 清理失败只告警，不回滚业务
- 错误码：400 `VERIFY_CODE_INVALID`、400 `VERIFY_CODE_EXPIRED`、429 `VERIFY_ATTEMPTS_EXCEEDED`
- 已认证且邮箱一致：幂等返回 200；邮箱不同：409 `ALREADY_VERIFIED`
- 邮箱已被其他账号认证：409 `CAMPUS_EMAIL_IN_USE`

### GET `/api/me/profile`

需要登录。

```json
{
  "userId": "1",
  "nickname": "小王",
  "avatarUrl": null,
  "college": "计算机与软件学院",
  "grade": "2024",
  "campusEmail": null,
  "verifyStatus": "UNVERIFIED",
  "accountStatus": "NORMAL",
  "profileCompleted": true,
  "tasteTags": ["SPICY", "LIGHT"]
}
```

- `nickname` / `college` / `grade` 是字符串，未填为空串
- `avatarUrl`、`campusEmail` 未设置为 `null`
- `profileCompleted`：昵称/学院/年级都非空

### PATCH `/api/me/profile`

需要登录。至少提交一个字段；只更新提交的非空字段。

```json
{ "nickname": "小王", "college": "计算机与软件学院", "grade": "2024" }
```

成功 `data` 同 `GET /api/me/profile`。

### GET `/api/me/identity`

需要登录。前端控制发起/加入按钮用。

```json
{
  "userId": "1",
  "nickname": "小王",
  "verifyStatus": "APPROVED",
  "accountStatus": "NORMAL",
  "campusEmail": "学号@email.szu.edu.cn",
  "college": "计算机与软件学院",
  "grade": "2024",
  "tasteTags": ["SPICY", "LIGHT"],
  "profileCompleted": true
}
```

- `verifyStatus`：`UNVERIFIED` / `PENDING` / `APPROVED` / `REJECTED`
- `accountStatus`：`NORMAL` / `RESTRICTED` / `BANNED`
- 未填资料时 `profileCompleted=false`，写操作返回 403 `PROFILE_INCOMPLETE`

### PUT `/api/me/taste-tags`

需要登录。

```json
{ "tasteTags": ["SPICY", "LIGHT"] }
```

成功 `data`：

```json
{ "tasteTags": ["SPICY", "LIGHT"] }
```

- 去重后 1～5 个
- 只允许 `SPICY` `LIGHT` `VEGETARIAN` `HALAL`
- 只写 `user_profile.taste_tags`，不整行更新

---

## 食堂查询

### GET `/api/canteens`

需要登录。只返回 `enabled=1`，按 id 升序。

成功 `data`：

```json
{
  "total": 2,
  "list": [
    { "canteenId": "1", "name": "荔园食堂", "location": "" },
    { "canteenId": "2", "name": "风华食堂", "location": "" }
  ]
}
```

- `canteenId` 是十进制字符串
- 不返回 `enabled=0` 的食堂

## 其他模块

转盘 `POST /api/spin` 由周星宇负责，饭局接口由张润琪/蔡鑫负责，字段和错误码以 `openapi_20261203.json` 为准，本文件不再展开旧稿。

改接口必须先改这份文档，再改代码。
