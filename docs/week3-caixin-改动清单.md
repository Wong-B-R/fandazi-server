# 第 3 周蔡鑫任务改动清单

> 分支：`feature/caixin-query-week3`（基于 `origin/feature/zhangrunqi-party-api` @ `ba53a4c`，该提交已包含郭锦旋公共基座 `4a5671a`）
> 契约基线：`openapi_20261203.json`（SHA256 `5684206a…34b0db3bc77`）、`sql/v2.1.1-fixed.sql` + `v2.1.2-patch.sql`
> 验证：`mvn test` → **11 个测试全部通过，BUILD SUCCESS**

---

## 一、这次拉了什么

- `git fetch --all --prune`：张润琪分支从 `cb0c9d6` 更新到 `ba53a4c`（把 v2 分支并进来了，公共基座和发起/取消接口已按第 3 周契约重做）
- 拉取 PR refs：`origin/pr/1`（旧 v1.3，作废）、`origin/pr/2`（我的 `aa29e72`）、`origin/pr/3`（周星宇 `89645d8`，基于旧基线，本轮未采用）
- 核对 SQL：仓库里的 `sql/v2.1.1-fixed.sql` 与群里基线原件 SHA256 完全一致（`60a88fd1…`）
- 新建分支 `feature/caixin-query-week3`，从最新基线出发，**没有在旧分支上做冲突合并**

---

## 二、行为改动（旧实现 → 第 3 周实现）

| # | 旧（第 2 周） | 新（第 3 周） | 对应要求 |
|---|---|---|---|
| 1 | 详情成员从 `user_party_record.left_at IS NULL` 反推 | **直接读 `party.member_ids` 数值 JSON 数组**，按数组顺序批量取人；`user_party_record` 只做历史 | 五-1 |
| 2 | `/joined` 默认排除已退出 | **默认 `includeHistory=true` 含退出/取消/结束历史**，`leftAt` 标识；`=false` 才只取当前有效 | 五-2 |
| 3 | `/joined` 可能包含本人发起的局 | **排除 `owner_id=本人`**，本人发起的只在 `created` | 五-3 |
| 4 | 筛选 keyword/cancelled/status/时间区间 | **`timeFilter` / `canteenId` / `tasteTags[]` / `onlyRecruiting`**；标签内部 OR、条件之间 AND | 五-4 |
| 5 | 单一 `mealTime` 升序 | **报名中 → 满员 → 终态**；活跃按时间/id 升序，终态按时间/id 降序；**先过滤排序再分页** | 五-5 |
| 6 | 依赖库里 status=4 | **`status=1/2` 且 `meal_time<=now` 即时派生 `FINISHED`**，不写库、不等定时任务 | 五-6 |
| 7 | 路径 `/api/meals`、`/mine`、`/joined` | **`/api/parties`、`/api/parties/{partyId}`、`/api/me/parties/created`、`/api/me/parties/joined`**；旧路径暂留兼容 | 五-7 |
| 8 | `pageNum` 默认 10、非法值静默改成 1 | **`page`**：公共列表默认 20、我的饭局默认 10；**0/负数/非整数→400**；>50 截断 50；超页空 list | 五-8、2.4 |
| 9 | 数字 ID、数字 status、中文 statusText | **ID 十进制字符串、状态枚举 `RECRUITING/FULL/CANCELLED/FINISHED`、时间 ISO 带 `+08:00`** | 五-9、2.5 |
| 10 | 列表 VO 有虚构的 title/tenantRemark | 全部按新 schema：`partyId/memberCount/capacity/owner{userId,nickname,tasteTags}` 等 | 2.3 |
| 11 | 读 `user_profile` 整行 | **只读 `taste_tags`**，列表/摘要不拉 `violation_records` | 五·特别注意 |
| 12 | 假设 member_ids 一定合法 | JSON 解析严格校验：**非数组/非整数/越界/重复 → 记录日志并跳过，不整体 500** | 坑 2 |

---

## 三、文件清单

### 新增（业务代码，全部在「我负责」范围内）

| 文件 | 作用 |
|---|---|
| `controller/PartyQueryController.java` | 4 个 GET 接口；标准路径 + 旧 `/api/meals*` 兼容别名 |
| `service/PartyQueryService.java`、`service/impl/PartyQueryServiceImpl.java` | 筛选、派生状态、排序、分页、成员快照、批量补全 |
| `dto/PartyQuery.java` | 新查询参数（page/pageSize/timeFilter/canteenId/tasteTags/onlyRecruiting/includeHistory） |
| `dto/PageData.java` | `{page,pageSize,total,hasMore,list}` |
| `dto/PartySummaryVO.java`、`PartyOwnerVO.java`、`PartyMemberVO.java`、`PartyDetailVO.java` | 新契约响应结构 |
| `dto/MyCreatedPartyVO.java`（+canCancel）、`MyJoinedPartyVO.java`（+leftAt） | 我的饭局两个列表项 |
| `dto/FieldErrorItem.java`、`QueryErrorData.java` | 400 校验错误 `data.errors[]` |
| `query/QueryValidator.java`、`ValidatedQuery.java` | 分页/筛选参数校验与归一化 |
| `query/QueryValidationException.java`、`QueryExceptionHandler.java` | 校验错误适配（自包含，不依赖队友改动） |
| `query/PartyMemberIds.java`、`TimeWindow.java` | member_ids 严格解析、时间窗口 |

### 修改

| 文件 | 改动 |
|---|---|
| `pom.xml` | 加 H2 test 依赖（只用于测试） |
| `src/test/java/.../FandaziServerApplicationTests.java` | 加 `@ActiveProfiles("test")`，冒烟测试不再连本机 MySQL |

### 新增测试与文档

- `src/test/resources/application-test.yml`、`test-schema.sql`、`test-data.sql`：H2 内存库，模拟 v2.1.1 的 9 个饭局、4 个用户、14 条参加记录
- `src/test/java/.../PartyQueryWeek3Test.java`：10 个 HTTP 级集成测试
- `docs/week3-caixin-api.md`：新接口契约
- `docs/week3-caixin-改动清单.md`：本文件
- `docs/组长问答清单.md`：按第 3 周重写

### 明确**没有改**的文件

`Result`、`BizException`、`GlobalExceptionHandler`、`LoginInterceptor`、`WebMvcConfig`、`JwtUtil`、`entity/User`、`entity/UserProfile`、`mapper/UserMapper`、`mapper/UserProfileMapper`、`entity/Party`、`PartyController`、`PartyServiceImpl`、任何 SQL 文件。

---

## 四、测试结果（11 passed）

`PartyQueryWeek3Test` 10 条 + 原有冒烟 1 条：

1. 列表字段/分页/owner 结构 — `listReturnsContractFieldsAndPagination`
2. 跨页排序：报名中→满员→终态 — `sortingPutsActiveFirstAndTerminalLast`
3. 多条件 AND、标签 OR、timeFilter — `filtersCombineWithAndAndTasteTagsInternallyOr`
4. FINISHED 派生 + 详情成员来自 member_ids（角色、取消快照） — `derivedFinishedAndDetailReadsMemberIds`
5. 脏 member_ids 跳过不 500 — `dirtyMemberIdsAreSkippedNot500`
6. 非法 partyId → 404 `PARTY_NOT_FOUND` — `invalidPartyIdReturns404`
7. created 含历史 + canCancel — `createdIncludesHistoryAndCanCancel`
8. joined 默认含历史/排除本人发起/includeHistory=false — `joinedDefaultsToHistoryAndExcludesOwnParties`
9. 分页 0/非整数 400、51 截断、超页空 list — `invalidPaginationReturns400AndOversizeIsClamped`
10. 无 token → 401 `UNAUTHORIZED` — `unauthorizedReturns401`

命令：`JAVA_HOME="C:/Program Files/Java/jdk-23" ./mvnw test`

---

## 五、与队友的关系（无需队友改动任何代码）

我的分支基于张润琪 `feature/zhangrunqi-party-api@ba53a4c`（该提交已含郭锦旋公共基座），相对它只有 **1 个提交 / 28 个文件**，且没有修改任何公共类、数据库脚本或队友的文件。

1. **代码零依赖**：当前 `Result` 已有 `ok(T)` 和 `fail(code, message, data)`，我直接用；`QueryExceptionHandler` 是我自己包里的类，负责产出契约要求的 `errors[]`，**不需要郭锦旋补任何东西**。
2. **可选清理（非必须）**：将来公共校验格式若统一成 `errors[]`，可以顺手删掉我的 `QueryExceptionHandler` / `FieldErrorItem` / `QueryErrorData`，不删也完全能跑。
3. **周星宇只涉及联测**：他的加入接口（`origin/pr/3`）合并后可以做真实联测，但这是**测试安排**，不是我的代码依赖；我的 `/joined` 现在就能用现有字段跑通。
4. **张润琪已对齐**：`ba53a4c` 的创建接口写 `member_ids=[发起人]`，与我的成员口径一致；取消写 `status=3` + `cancelled_at`，我的列表/详情/我的三处都能正确显示 `CANCELLED`。
5. **建库**：验收用 `v2.1.1-fixed.sql` + `v2.1.2-patch.sql`；本地 MariaDB 用 `v2.1.1-mariadb-compat.sql`。我的查询不依赖 MySQL 专有 CHECK。
