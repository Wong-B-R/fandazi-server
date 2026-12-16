# 饭搭子 · 12 月 16 日前后端联调版

请先看 [润琪联调交接与启动步骤](docs/联调交接.md)。本分支使用新版 SQL 和管理页面，以下为星宇原版记录，旧启动脚本和测试数字不用于本轮验收。

---

# 饭搭子 · 后端（集合助手版）

本分支（`feat/meeting-assistant-backend`）按**集合助手版**数据库补齐后端：
饭局与参与权限、集合牌与位置、快捷群聊（去重/未读游标）、座位置顶、站内提醒。
完整说明见 [docs/集合助手版后端说明.md](docs/集合助手版后端说明.md)。

## 数据库

- 建表：`sql/collection-assistant.sql`（集合助手版 17 表 / 34 外键）
- 本地演示/测试种子：`sql/local-seed-meeting.sql`（7 个测试账号：1/2/3/7 已认证、4 未认证、5 管理员、6 封禁；3 个食堂、5 个窗口、3 个设施）
- 旧版 `v2.1.*.sql`、`local-seed.sql` 仅作历史留存，不再用于本分支

本地 MariaDB（XAMPP，端口 3307，root 空密码）示例：

```powershell
D:\xampp\mysql\bin\mysql.exe -h 127.0.0.1 -P 3307 -u root -e "CREATE DATABASE IF NOT EXISTS fandazi_meeting CHARACTER SET utf8mb4;"
cmd /c "D:\xampp\mysql\bin\mysql.exe -h 127.0.0.1 -P 3307 -u root --default-character-set=utf8mb4 fandazi_meeting < sql\collection-assistant.sql"
cmd /c "D:\xampp\mysql\bin\mysql.exe -h 127.0.0.1 -P 3307 -u root --default-character-set=utf8mb4 fandazi_meeting < sql\local-seed-meeting.sql"
```

> 用 `cmd /c "... < file"` 而不是 PowerShell 管道直传：PowerShell 5.1 管道给原生程序默认按 ASCII 编码，中文种子会丢字（文件本身是 UTF-8 无 BOM）。

`src/main/resources/application-local.yml`（git 忽略，按 `application-local.example.yml` 自行创建）里把
`spring.datasource.url` 指向你的库，例如 `jdbc:mysql://localhost:3307/fandazi_meeting?...`。

## 启动与测试

```powershell
.\mvnw.cmd -B -DskipTests package
java -jar target\fandazi-server-0.0.1-SNAPSHOT.jar --server.port=8080
# 测试（H2 内存库，不依赖本地 MySQL）
.\mvnw.cmd -B test
```

真实 MySQL 8 测试（可选，需要 Docker；20 项 = 16 项接口/上下文 + 4 个 MySQL 专属并发回归，约 30 秒）：

```powershell
docker run -d --name fandazi-mysql8-meeting-it --rm -e MYSQL_ROOT_PASSWORD=meeting-it-pw -e TZ=Asia/Shanghai `
  -p 127.0.0.1:13417:3306 mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci
.\mvnw.cmd -B test -Dmeeting.test.profile=mysql-it
```

`-Dmeeting.test.profile=mysql-it` 会切到 `src/test/resources/application-mysql-it.yml`
（默认连 `127.0.0.1:13417` 的 `fandazi_meeting_mysql8_it`，自动重建表并导入种子）。
2026-12-16 已在 MySQL 8.4.13 上跑通 **20/20**（默认 H2 为 16 通过 + 4 个 MySQL 专属并发用例跳过）。

- 手机验证码登录（`/api/auth/phone/code` + `/api/auth/phone/login`）在本地/测试环境**验证码固定 `123456`**，没有接真实短信。
- `GET /api/dev/token?userId=1` 仅 local/test profile 可用，方便本地联调。
- 验证记录：H2 `mvnw test` 16 通过（4 个 MySQL 并发用例跳过）、**MySQL 8.4.13** 20/20；本机 MariaDB 10.11 HTTP 冒烟通过（见说明文档第 4 节）。2026-12-16 已修复润琪缺陷清单 4 条。

## 旧版脚本说明

`scripts/local.py`、`scripts/verify_http.py`、`compose.yaml` 是 v2.1 旧库的 Docker 联调脚本，**未适配集合助手版**，请勿直接用于本分支。旧 `docs/当前交付说明.md` 等历史文档同理。
