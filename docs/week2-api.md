# 第 2 周接口 · 饭局查询（蔡鑫）

> **重要：不改动数据库。** 本接口完全基于团队现有 `party` / `user_party_record` / `user` / `canteen` 表。
> 字段含义以团队 ER 图为准；本文档只说明查询侧如何使用这些字段。

统一返回 `{ "code": 0, "message": "ok", "data": {} }`；除探活/登录外均需
`Authorization: Bearer <token>`。

## 字段语义（最容易搞错的两处）

| 含义 | 判断依据 | 不要用什么 |
|---|---|---|
| 饭局是否取消 | `party.status=3` 或 `cancelled_at IS NOT NULL` | 两者由 DB 约束绑定，任选其一 |
| 用户是否仍在参与 | `user_party_record.left_at IS NULL` | ❌ 任何 status 字段 |
| 参与人数 | 直接读 `party.current_count`（周星宇维护） | 不在查询侧重新统计 |

---

## GET /api/meals （亦可 /api/parties）

浏览列表 + 筛选，兼容两种路径前缀。返回 `Page<PartyListItemVO>`。

查询参数（全部可选）：

| 参数 | 类型 | 说明 |
|---|---|---|
| pageNum / pageSize | int | 默认 1 / 10，pageSize 最大 50 |
| keyword | string | 同时模糊匹配 `remark` 和 `tenant_remark` |
| canteenId | long | 食堂 id 精确匹配 |
| cancelled | boolean | true=只看已取消，false=只看未取消，不传=不限 |
| status | int | `party.status` 报名状态筛选，不传=不限 |
| startTime / endTime | datetime | 就餐时间区间，如 `2026-12-02T00:00:00` |

`data.records` 示例：

```json
{
  "id": 1,
  "ownerId": 1,
  "ownerNickname": "张润琪",
  "ownerAvatar": "",
  "remark": "荔园午饭搭子",
  "canteenId": 1,
  "canteenName": "荔园食堂",
  "windowName": "一楼套餐窗口",
  "mealTime": "2026-12-02T12:00:00",
  "maxCount": 4,
  "currentCount": 2,
  "status": 0,
  "cancelled": false,
  "cancelledAt": null,
  "statusText": "报名中"
}
```

> `party` 表没有 `title`/`tenantRemark` 字段，前端标题请用 `remark`。

## GET /api/meals/{id}

详情。返回 `PartyDetailVO`（继承列表字段），额外字段：

```json
{
  "tastePref": "[\"爱吃辣\"]",
  "payType": 0,
  "joinedByMe": true,
  "members": [
    { "userId": 2, "nickname": "蔡鑫", "avatar": "", "joinedAt": "2026-12-01T11:00:00" }
  ]
}
```

- 已取消的局同样可查，`cancelled=true`、`cancelledAt` 有值
- `members` 与 `joinedByMe` 只算 `left_at IS NULL`，已退出成员不出现

## GET /api/meals/mine

我创建的饭局（`party.creator_id = 当前用户`）。含已取消的局，`cancelled` 原样透出。

## GET /api/meals/joined

我加入的饭局。取 `user_party_record.user_id = 当前用户 AND left_at IS NULL` 对应的 party。

- 已退出的局不出现
- 已加入但后来被取消的局仍出现，并显示 `cancelled=true`

---

## 验收流程（对应任务截图）

1. 张润琪创建饭局 → 列表与详情能查到
2. 张润琪取消饭局（写 `cancelled_at`）→ 我的饭局与详情显示「已取消」
3. 周星宇加入成功（写 `joined_at`、更新 `current_count`）→ 详情人数增加、我加入的出现该局
4. 周星宇退出成功（写 `left_at`、更新 `current_count`）→ 人数减少、成员状态更新、我加入的不出现
5. 边界：周星宇加入已取消的局应被拒绝（周星宇接口责任，本侧只负责展示）

## 与队友的对齐点

- **张润琪**：取消饭局写 `party.status=3` 且 `cancelled_at` 非空（DB 约束要求两者一致）
- **周星宇**：加入/退出操作 `user_party_record.joined_at` / `left_at`，并同步维护 `party.current_count`；
  本侧人数直接读 `current_count`，不再自行统计，两边必须一致
- **郭锦旋**：Swagger 分组名「饭局查询（蔡鑫）」可直接导入 Apifox
