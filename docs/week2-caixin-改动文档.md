# 蔡鑫 · 第 2 周任务改动文档

> 项目路径：`C:\Users\tacit\Desktop\ruanjaingogc\fandazi-server-main\fandazi-server-main`
> 任务：浏览列表、筛选、查看详情、查看我的饭局
>
> **重要更正：不改动数据库。** 团队经理明确不需要改库，实现完全基于团队现有 ER 图
> （`party` / `user_party_record` / `user` / `canteen`）。之前误建的 `sql/week2.sql` 已删除。

---

## 一、任务与验收对照

| 任务项 | 落地接口 | 状态 |
|---|---|---|
| 浏览列表 | `GET /api/meals` | 已实现，分页卡片 |
| 筛选 | keyword / canteenId / cancelled / status / 时间区间 | 已实现，可组合 |
| 查看详情 | `GET /api/meals/{id}` | 已实现，含成员名单与是否已加入 |
| 查看我的饭局 | `/mine`（我创建的）、`/joined`（我加入的） | 已实现 |
| 取消状态正确展示 | 全部接口 | 按 `status=3` 或 `cancelled_at` 判断 |
| 已退出成员不算参与 | joined / 详情名单 | 按 `left_at IS NULL` 判断 |

## 二、两个关键字段语义（来自团队 ER 图）

| 想要判断 | 依据 | 容易误用 |
|---|---|---|
| 饭局是否取消 | `party.status=3` 或 `cancelled_at IS NOT NULL` | 队友契约四态，DB 约束绑定 |
| 用户是否仍参与 | `user_party_record.left_at IS NULL` | ❌ 任何 status 字段 |
| 参与人数 | 直接读 `party.current_count` | ❌ 在查询侧重新统计（会与周星宇维护的值不一致） |
| 列表标题 | `party.remark`，副标题 `tenant_remark` | ❌ `title`（表里根本没有这个字段） |

---

## 三、改动文件清单

### 新增（业务代码）

| 文件 | 作用 |
|---|---|
| `entity/Party.java` | 饭局实体，严格对齐 ER 图字段 |
| `entity/UserPartyRecord.java` | 参与记录实体，用 joined_at/left_at |
| `entity/User.java` | 用户只读映射（对齐 ER 图字段） |
| `entity/Canteen.java` | 食堂只读映射（含 location） |
| `mapper/PartyMapper.java` | 饭局 Mapper |
| `mapper/UserPartyRecordMapper.java` | 参与记录 Mapper |
| `mapper/UserMapper.java` | 用户只读 Mapper |
| `mapper/CanteenMapper.java` | 食堂只读 Mapper |
| `dto/PartyQuery.java` | 筛选参数（含 cancelled 布尔） |
| `dto/PartyListItemVO.java` | 列表卡片 |
| `dto/PartyDetailVO.java` | 详情 |
| `dto/PartyMemberVO.java` | 详情成员项 |
| `service/PartyQueryService.java` | 查询服务接口 |
| `service/impl/PartyQueryServiceImpl.java` | 查询实现 |
| `controller/PartyQueryController.java` | 4 个接口，兼容 `/api/meals` 与 `/api/parties` |

### 新增（文档与测试）

| 文件 | 作用 |
|---|---|
| `docs/week2-api.md` | 接口契约，供前端/Apifox 对齐 |
| `docs/week2-caixin-改动文档.md` | 本文档 |
| `src/test/resources/application-test.yml` | H2 测试配置 |
| `src/test/resources/test-schema.sql` | 模拟团队表结构（仅内存测试，不改团队库） |
| `src/test/resources/test-data.sql` | 验收数据（含已取消局、已退出成员） |
| `src/test/java/com/szu/fandazi/PartyQueryIntegrationTest.java` | 6 个验收场景测试 |

eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIyIiwiaWF0IjoxNzk2MDk1NjA1LCJleHAiOjE3OTY3MDA0MDV9.aC4F5imtcF_jv1ElD1baAlKAXaHMxig9VuphV8H6j0I
### 修改（既有文件）


| 文件 | 改动 |
|---|---|
| `pom.xml` | 新增 `com.h2database:h2`（test scope） |
| `src/test/java/com/szu/fandazi/FandaziServerApplicationTests.java` | 加 `@ActiveProfiles("test")`，不依赖本机 MySQL 配置 |

### 已删除

| 文件 | 原因 |
|---|---|
| `sql/week2.sql` | 团队经理说不需要改数据库，留着会误导 |
| 旧 `Meal*` / `MealMember*` 实体、Mapper、DTO、Service、Controller、测试 | 表结构假设错误，已按 ER 图重写 |

---

## 四、如何检测任务完成质量

### 第 1 层：编译

```bash
cd C:\Users\tacit\Desktop\ruanjaingogc\fandazi-server-main\fandazi-server-main
set JAVA_HOME=C:\Program Files\Java\jdk-23
.\mvnw -DskipTests compile
```

看到 `BUILD SUCCESS` 即通过。你本机默认 `JAVA_HOME` 指向不存在的 `D:\cin\java`，需临时设置或改系统环境变量。

### 第 2 层：自动化测试（最核心）

```bash
.\mvnw test
```

当前结果：**7 个测试全部通过**。6 个新测试覆盖：

- 列表人数读 `current_count`；已取消局 `status=3` 且 `cancelled=true`
- 关键字/食堂/是否取消/报名状态筛选
- 详情：已退出成员不在名单、`joinedByMe` 正确、取消时间可见
- 我创建的含已取消局
- 我加入的排除 `left_at` 非空成员，但已取消局仍显示
- 不存在的饭局返回业务异常

判断质量的方法：打开 `PartyQueryIntegrationTest.java`，每个 `@DisplayName` 对应一条验收规则，逐条核对是否覆盖截图要求。

### 第 3 层：接口实测

配好 `application-local.yml`，启动 `.\mvnw spring-boot:run`，然后：

```bash
curl "http://localhost:8080/api/dev/token?userId=2"
set TOKEN=上一步返回的token
curl -H "Authorization: Bearer %TOKEN%" "http://localhost:8080/api/meals"
curl -H "Authorization: Bearer %TOKEN%" "http://localhost:8080/api/meals?cancelled=true"
curl -H "Authorization: Bearer %TOKEN%" "http://localhost:8080/api/meals/1"
curl -H "Authorization: Bearer %TOKEN%" "http://localhost:8080/api/meals/mine"
curl -H "Authorization: Bearer %TOKEN%" "http://localhost:8080/api/meals/joined"
```

判断标准：`code=0`；取消局 `cancelled=true`；已退出成员不在名单。
Swagger：`http://localhost:8080/swagger-ui.html`，分组「饭局查询（蔡鑫）」。

### 第 4 层：三人联调

1. 张润琪创建 → 列表/详情可查
2. 张润琪取消（写 `status=3` + `cancelled_at`）→ 我的饭局/详情显示已取消
3. 周星宇加入（写 `joined_at`、更新 `current_count`）→ 人数+1、我加入的出现
4. 周星宇退出（写 `left_at`、更新 `current_count`）→ 人数-1、我加入的不出现

---

## 五、如何推送最新代码

### ⚠️ 当前 Git 现状（高风险）

- Git 仓库根目录是 `C:\Users\tacit`（**用户主目录**），不是项目目录
- 远程是个人仓 `https://github.com/tacit18/tacit.git`，项目文件一个都没被跟踪
- 主目录里已有 staged 的个人文件（AppData、Documents 等）

**绝对不要在项目目录执行 `git add .` 或 `git commit`**，否则会把个人文件推上 GitHub，后果不可逆。

### 推荐做法

向组长要团队仓库地址，然后：

```bash
git clone <团队仓库地址> C:\Users\tacit\Desktop\fandazi-server-team
cd C:\Users\tacit\Desktop\fandazi-server-team
git checkout -b feature/caixin-query

# 只复制项目文件过去（sql/ 这次没有新增，不用复制）
# 复制：docs/、src/、pom.xml

git add docs/ src/ pom.xml
git status                      # 确认只有项目文件
git commit -m "feat: 蔡鑫完成饭局查询接口（列表/筛选/详情/我的饭局）"
git pull --rebase origin main
git push -u origin feature/caixin-query
```

若团队还没有仓库，先在项目目录 `git init`，再 `git remote add origin <地址>`，
用 `git rev-parse --show-toplevel` 确认根目录指向项目而不是 `C:\Users\tacit`，后续步骤相同。

### 推送前检查清单

- [ ] `git status` 只有项目文件，无 `AppData/`、`Documents/`、`.claude/` 等
- [ ] `git rev-parse --show-toplevel` 指向项目目录
- [ ] `.\mvnw test` 全部通过
- [ ] `docs/week2-api.md` 已同步（团队约定：先改文档再改代码）
- [ ] commit message 说清「谁的什么任务」
- [ ] 推送后到仓库网页确认分支和文件都在

---

## 六、下一步建议

1. 跟张润琪确认：取消饭局写 `status=3` 且 `cancelled_at` 非空
2. 跟周星宇确认：退出写 `left_at` 且同步维护 `current_count`；查询侧人数直接读该字段，两边必须一致
3. 联调重点：取消后的状态在列表/详情/我的饭局三处都显示「已取消」
