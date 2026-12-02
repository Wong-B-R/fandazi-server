# 第 1～2 周接口（用户与认证部分已按 v2.1 更新）

统一返回：

```json
{ "code": "OK", "message": "ok", "data": {}, "traceId": "..." }
```

- `code === "OK"` 成功
- 失败使用真实 HTTP 状态：400 `VALIDATION_FAILED`、401 `UNAUTHORIZED`、403 `PERMISSION_DENIED`、404 `NOT_FOUND`、409 业务冲突
- 错误响应 `data` 为 `null`；参数错误时 `data.errors` 一次列出全部字段错误
- 响应头同时返回 `X-Trace-Id`，前端反馈问题时带上

除登录、探活外，请求头都要带：

```
Authorization: Bearer <token>
```

---

## 已有（组长）

### GET `/api/hello`

不需要登录。用来确认后端活着。

`data` 示例：`"fandazi backend is running"`

---

## 组员4 · 用户与认证

### POST `/api/auth/wx-login`

不需要登录。

请求：

```json
{ "code": "wx.login拿到的code" }
```

成功 `data`：

```json
{
  "token": "jwt字符串",
  "needProfile": true
}
```

- `needProfile`：昵称/学院/年级是否还没填完
- 验收：授权后进首页；拒绝授权则前端不调用本接口，停在登录页

### POST `/api/auth/campus/send-code`

需要登录。

```json
{ "email": "学号@email.szu.edu.cn" }
```

- 只接受 `@email.szu.edu.cn` 后缀
- 验证码写入 Redis：`campus:code:{email}`，6 位数字，TTL 10 分钟
- 未接邮件服务时验证码打印在后端控制台，接口仍返回成功

### POST `/api/auth/campus/verify`

需要登录。

```json
{ "email": "学号@email.szu.edu.cn", "code": "123456" }
```

- 验证码正确：`verify_status = 2`、`verified = 1`，写入 `campus_email`
- 验证码一次性；错误验证码不消费；10 分钟过期
- 同一邮箱已被其他账号认证时返回 400
- 验收：头像旁显示「已认证」；身份接口 `blockedReason` 变为 `null`

### GET `/api/me`

需要登录。返回当前用户。

```json
{
  "id": "1",
  "nickname": "小王",
  "avatar": "",
  "college": "计算机与软件学院",
  "grade": "2024",
  "verified": true,
  "creditScore": 100,
  "tastes": ["SPICY", "LIGHT"]
}
```

- `id` 为十进制字符串
- `verified` 等价于 `verify_status === 2`
- `creditScore` 来自 `user_profile.credit_score`
- `tastes` 为英文枚举

### PUT `/api/me`

需要登录。首次完善资料。

```json
{
  "nickname": "小王",
  "college": "计算机与软件学院",
  "grade": "2024"
}
```

三项都必填。

### GET `/api/me/identity`

需要登录。返回身份与权限状态，供前端控制发起/加入按钮。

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
  "canCreateParty": true,
  "canJoinParty": true,
  "blockedReason": null
}
```

- `verifyStatus`：`UNVERIFIED` / `PENDING` / `APPROVED` / `REJECTED`
- `accountStatus`：`NORMAL` / `RESTRICTED` / `BANNED`
- `blockedReason` 账户优先：`ACCOUNT_BANNED` → `ACCOUNT_RESTRICTED` → `NOT_VERIFIED` → `PENDING_REVIEW` → `REJECTED` → `null`
- `canCreateParty` / `canJoinParty`：`verify_status=2 && status=1` 时为 `true`

### GET `/api/me/tastes`

需要登录。返回英文枚举数组，例如 `["SPICY","LIGHT"]`。

### PUT `/api/me/tastes`

需要登录。

```json
{ "tastes": ["SPICY", "LIGHT", "VEGETARIAN"] }
```

- 至少 1 个、最多 5 个，自动去重
- 只允许 `SPICY` `LIGHT` `VEGETARIAN` `HALAL`
- 入库写 `user_profile.taste_tags` JSON；库里同样存英文
- 验收：显示在个人主页（饭局卡片第 2 周再带上）

---

## 组员5 · 食堂数据与转盘

### GET `/api/canteens`

需要登录。转盘「排除食堂」用。

`data`：

```json
[
  { "id": 1, "name": "荔园食堂" },
  { "id": 2, "name": "风华食堂" }
]
```

### POST `/api/spin`

需要登录。

```json
{ "excludeCanteenIds": [1] }
```

`excludeCanteenIds` 可空数组。

成功 `data`：

```json
{
  "canteen": "风华食堂",
  "windowName": "风华面档",
  "dish": "牛肉汤面",
  "remainTimes": 4
}
```

验收：

1. 3 秒内前端出结果（动画在前端，接口立刻返回即可）
2. 可排除不想去的食堂
3. 同一用户每天最多 5 次，第 6 次：`code=400, message=别挑了，就它吧`

---

## 组员1 / 2 / 3 对照

| 前端页面 | 调用 |
|---|---|
| 登录 | `POST /api/auth/wx-login` |
| 个人中心 | `GET/PUT /api/me`，`GET/PUT /api/me/tastes`，校园认证两个接口 |
| 转盘 | `GET /api/canteens`，`POST /api/spin` |
| 饭局（本周） | 继续用 `GET /api/hello` 练手，不接新接口 |

改接口必须先改这份文档，再改代码。
