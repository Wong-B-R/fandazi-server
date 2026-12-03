# 蔡鑫第 3 周查询接口：业务逻辑与代码跳转地图

> 分支 `feature/caixin-query-week3`，提交 `8c07b9e`。以下行号均按当前代码核对，可直接用 IDEA 的 `Ctrl+G` 跳到对应行。

## 0. 一句话总述

我只负责**只读查询侧**的 4 个 GET 接口。数据来自 `party`（主表）、`user_party_record`（参与历史）、`user` / `user_profile` / `canteen`（信息补全）。**当前成员以 `party.member_ids` 为唯一权威来源**，`user_party_record` 只用来还原"我加入过哪些局、什么时候退出的"。

## 1. 请求链路（从外到内，按跳转顺序）

| 顺序 | 层 | 代码位置 | 作用 |
|---|---|---|---|
| 1 | 拦截注册 | `config/WebMvcConfig.java:17-23` | `/api/**` 全部过登录拦截，放行 hello / auth / dev |
| 2 | 登录校验 | `interceptor/LoginInterceptor.java:19-33` | 解析 `Bearer token`，写入 `UserContext`；缺 token → 401 |
| 3 | 接口入口 | `controller/PartyQueryController.java:29-49` | 4 个 GET，标准路径 + 旧 `/api/meals*` 兼容 |
| 4 | 参数校验 | `dto/PartyQuery.java:13-33` → `query/QueryValidator.java:22-80` | page/pageSize 用 String 接收，非法值统一 400 |
| 5 | 业务核心 | `service/impl/PartyQueryServiceImpl.java:78-199` | 过滤 → 排序 → 分页 → DTO 补全 |
| 6 | 数据访问 | `mapper/PartyMapper.java`、`UserPartyRecordMapper`、`UserMapper`、`UserProfileMapper`、`CanteenMapper` | 批量查询，避免 N+1 |
| 7 | 出参封装 | `dto/PageData.java:17-25` + 各 VO | `{page,pageSize,total,hasMore,list}` |
| 8 | 异常出口 | `query/QueryExceptionHandler.java:21-25`、`common/GlobalExceptionHandler.java:25-29,62-67` | 400 校验错误 / 401 / 404 / 500 |

## 2. 四个接口逐条拆解

### 2.1 浏览和筛选饭局 `GET /api/parties`

- 入口：`PartyQueryController.java:28-31` → `PartyQueryServiceImpl.java:78-99`
- 校验：`:79` 调 `QueryValidator.validate(query, 20)`（列表默认 pageSize=20）
- 条件下推 SQL：`:81-87` — `canteenId`、`timeFilter`，且只 `select` 8 个必要列
- 时间窗：`applyTimeFilter` `:289-308`（今天午/晚、明天，按 `Asia/Shanghai`）
- 内存过滤：`:91-95` — `onlyRecruiting`、`tasteTags`（标签内部 OR、条件间 AND）、排序
- 标签匹配：`matchesTags` `:281-287`，读 `user_profile.taste_tags`
- **先过滤排序再分页**：`slice` `:393-397`
- DTO 补全：`:220-244` `toSummary`，`:209-218` `loadContext`，`:246-253` `toOwner`

### 2.2 饭局详情 `GET /api/parties/{partyId}`

- 入口：`PartyQueryController.java:34-37` → `PartyQueryServiceImpl.java:102-133`
- ID 合法性：`:103-105` + `QueryValidator.isValidId` `:95-105`；失败走 `notFound()` `:399-401` → 404
- 状态/基础字段：`:111-115`、`:232-244`、支付方式 `:377-387`
- **成员名单**：`:117-131`，按 `party.member_ids` 数组顺序生成；发起人为 `OWNER`，其余为 `MEMBER`
- **脏数据兜底**：`query/PartyMemberIds.java:24-56` — 非数组/非整数/越界/重复/超 6 人，只记日志并返回空列表，不整体 500
- 时间格式：`formatTime` `:389-391`，ISO 8601 带 `+08:00`

### 2.3 我发起的饭局 `GET /api/me/parties/created`

- 入口：`PartyQueryController.java:40-43` → `PartyQueryServiceImpl.java:136-159`（`userId` 来自 Controller `:42` 的 `UserContext.get()`）
- 查询：`:138-141` — `eq(owner_id, userId)` + 只查必要列
- 排序分页：`:143-144`（复用同一套 `PARTY_ORDER`）
- `canCancel` `:146-155`：当前用户 `verifyStatus=2` 且 `status=1`，且饭局处于活跃态

### 2.4 我加入的饭局 `GET /api/me/parties/joined`

- 入口：`PartyQueryController.java:46-49` → `PartyQueryServiceImpl.java:162-199`
- 历史记录：`:164-177` — 查 `user_party_record` 的 `party_id` / `left_at`，建 `leftAtByParty` 映射
- 取饭局并排除本人发起：`:178-181`
- **默认含历史**：`:183-187` + `isCurrent` `:337-341` — `includeHistory=false` 时只保留"未退出 + 活跃 + 在 member_ids 中"
- 排序：`joinedOrder` `:343-357` — 当前局在前按时间升序，历史局在后按时间降序
- `leftAt` 出参：`:195`（历史退出时间）

## 3. 关键业务规则速查

| 规则 | 实现位置 | 说明 |
|---|---|---|
| 当前成员口径 | `PartyMemberIds.java:24-56`、Service `:117-131` | 只看 `party.member_ids`，不看 `user_party_record` 是否在场 |
| 状态派生 | `effectiveStatus` `:311-326` | 3→CANCELLED，4→FINISHED；1/2 且已过 `meal_time` 即时派生 FINISHED（不写库） |
| 列表排序 | `PARTY_ORDER` `:57-69`、`group` `:359-362` | 报名中→满员→终态；活跃按时间/id 升序，终态降序 |
| 分页 | `QueryValidator.java:25-29,107-123` | page 默认 1；列表 pageSize 20 / 我的 10；>50 截断；0/负数/非整数→400 |
| 分页外壳 | `PageData.java:17-25` | `hasMore = page * pageSize < total` |
| ID 与枚举 | `PartyQuery.java:16-32`、`QueryValidator.java:16-17,82-105` | ID 字符串 BIGINT；timeFilter/tasteTags 枚举白名单 |
| 错误码 | `QueryExceptionHandler.java:21-25`、`Service:399-401`、`GlobalExceptionHandler.java:25-29` | 400 参数校验 / 401 未登录 / 404 饭局不存在 / 500 兜底 |

## 4. 测试对照表（`src/test/java/com/szu/fandazi/PartyQueryWeek3Test.java`）

| 行号 | 测试方法 | 覆盖点 |
|---|---|---|
| 44 | `listReturnsContractFieldsAndPagination` | 字段结构、分页外壳 |
| 67 | `sortingPutsActiveFirstAndTerminalLast` | 跨页排序 |
| 79 | `filtersCombineWithAndAndTasteTagsInternallyOr` | 组合筛选、标签 OR |
| 99 | `derivedFinishedAndDetailReadsMemberIds` | FINISHED 派生、详情成员快照 |
| 122 | `dirtyMemberIdsAreSkippedNot500` | 脏数据兜底 |
| 130 | `invalidPartyIdReturns404` | 非法 ID → 404 |
| 137 | `createdIncludesHistoryAndCanCancel` | 我发起的含历史 + canCancel |
| 149 | `joinedDefaultsToHistoryAndExcludesOwnParties` | joined 历史与排除本人发起 |
| 164 | `invalidPaginationReturns400AndOversizeIsClamped` | 400 与 pageSize 截断 |
| 182 | `unauthorizedReturns401` | 未登录 401 |

运行：`JAVA_HOME="C:/Program Files/Java/jdk-23" ./mvnw test`（11 passed）。

## 5. 与队友的契约边界

- **张润琪**写 `party.owner_id / status / member_ids / current_count / cancelled_at`；我只读，用来判断状态、成员、人数。
- **周星宇**写 `user_party_record.left_at`；我只读，用来还原参与历史。
- **郭锦旋**提供 JWT / `UserContext` / `Result` / 公共异常处理；我复用，未改任何公共文件。
- 公共基座已包含在基线里，代码不需要队友任何改动；`QueryExceptionHandler` 是我自己的类，直接产出契约要求的 `errors[]`（将来公共格式统一后可选删除）。

## 6. IDEA 跳转快捷键

- `Ctrl + 点击` / `Ctrl + B`：跳到类或方法定义
- `Alt + F7`：查找引用（看接口被谁调用）
- `Double Shift`：按类名搜索（如搜 `PartyQueryServiceImpl`）
- `Ctrl + G`：输入行号直接跳（本文所有 `文件:行号` 都可用）
- `Ctrl + Shift + F`：全局文本搜索（如搜 `member_ids`）
