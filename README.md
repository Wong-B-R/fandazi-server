# 饭搭子 · 后端整合联调版

从团队最新 GitHub 提交重新整合，未使用此前 Codex 的旧整合代码。接口以 contracts/apifox-9067214.openapi.json 为准；数据库采用 v2.1.1-fixed.sql + v2.1.2-patch.sql。旧 docs 和 SQL 草稿仅供溯源。

## 启动

需要 JDK 17+、Python 3.9+、已启动的 Docker Desktop。本地交付 ZIP 已含 JAR；从 GitHub 克隆或下载源码时，脚本会通过 Maven Wrapper 首次构建，无需手动安装 Maven 或 npm，首次需联网下载依赖。双击“启动后端.cmd”，或在本目录运行：

```powershell
python scripts/local.py start
```

后端地址 http://127.0.0.1:18080；MySQL 端口 13416，Redis 端口 17389，均只监听本机。首次启动自动创建独立数据库 fandazi_integration 并导入样例；后续保留本地记录，不连接或迁移你们原来的库。

JWT 密钥首次生成在 .local/jwt.secret，不提交、不打进 ZIP。运行 JAR 复制到 .local，避免 Windows 下构建覆盖运行文件。

停止本目录启动的 Java 服务：

```powershell
python scripts/local.py stop
```

停止不删数据库。替换版本前先停止。Docker 服务可另用 docker compose stop 停止。

## 到时状态同步

默认每分钟整点按 Asia/Shanghai 时间，把 `status IN (1,2)` 且 `meal_time <= 当前时间` 的饭局更新为 `4`（已结束）。只更新状态及数据库自动维护的更新时间，保留成员、人数、取消时间和参加历史；已取消、已结束、未来饭局不受影响。接口仍保留按时间判断结束的逻辑。

每批最多 500 条、单轮最多 20 批，各批独立提交；服务恢复后会继续处理积压，超过单轮上限的留待后续分钟。无需新增表或修改 Apifox。需要关闭自动任务时可设置 `fandazi.party.finish.enabled=false`；测试 profile 关闭自动调度，由 mapper 测试和真实 MySQL 自动调度回归分别验证。

## 本地账号

1 为发起同学，2 为参加同学（前端默认），3 为另一位参加同学；均已认证且资料完整。4 是未认证账号。仅 local/test profile 提供 GET /api/dev/token?userId=2，本地前端明确配置 localDevUserId 后使用；正式登录走 wx.login 与 /api/auth/wechat/login。

## 验证

```powershell
.\mvnw.cmd -B package
python scripts/local.py test --skip-build
```

Windows UTF-8 已由 .mvn/jvm.config 与 local.py 统一设置。Maven 运行 25 项 Java/H2 检查。test 命令在 18081 上启动独立实例，执行 14 组真实 HTTP + MySQL/Redis 回归并退出，只重置 fandazi_integration_test，不重置主联调库。最后一组会等待实际分钟定时器触发，最多等待 75 秒。结果保存在 .test-output/http-results.json。

已覆盖当前范围的 17 个接口操作；临时群聊在当前契约描述中排除。检查包括响应结构、类型、错误码、分页、空结果、不同排序、最后一席并发、退出整体回滚、迟退去重、邮箱认证与首次登录并发、转盘限额。响应 schema 检查不是完整 OpenAPI 验证器。H2 JSON_CONTAINS 使用 test-only alias，生产 MySQL 使用原生函数，关键流程另经真实 MySQL 验证。

列表筛选、排序、COUNT 和 LIMIT/OFFSET 已在数据库完成；本次未做容量或吞吐压测。

## 真实外部服务

本地无 WX_SECRET 时使用替代微信身份；SMTP 未配置时验证码仅写本地日志。真实微信 code2session 与实际邮件投递尚未验证。通过环境变量或 Git 忽略的 application-local.yml 配置 WX_SECRET、MAIL_HOST、MAIL_PORT、MAIL_USERNAME、MAIL_PASSWORD、MAIL_FROM。真实部署另配数据库账号、JWT_SECRET，并使用不启用 local/test 的环境。真机需可访问的服务地址和合法 HTTPS 域名。

## 配套仓库与审阅

配套前端：https://github.com/Wong-B-R/fandazi-miniprogram/tree/integration/backend-contract-20261203

本分支为独立整合候选版，未合并到 main。旧待办已归档至 docs/历史记录，当前范围见 docs/当前交付说明.md。

## 本地管理员

在后端目录的 `.local/admin.properties` 中设置 `food.admin.username` 和 `food.admin.password`，每行一项，格式为键=值。该文件不入 Git。修改后重启后端生效。未配置密码时禁止管理员登录。

运行 python3 scripts/local.py start，打开 http://127.0.0.1:18080/admin.html，使用账号密码登录。管理员会话与小程序用户登录分开。

沿用 v2.1.1 和 v2.1.2 的原表结构。认证更新 user.verify_status 和 verified，菜品编辑更新 dish.name 和 stall_id。证件、评价、图片及下架记录存放在后端工作目录的 .local/food.json，审核后清除证件图片。该文件不入 Git。单机运行，重启沿用同一文件，切换数据库时请通过 FOOD_FILE 指定各自的文件。

暖食版提交后点后台「刷新」，选图或修改菜品后点该行「保存」。重新进入小程序对应页面查看结果。开发令牌仅供本机联调。

### 可选的校园认证演示

用 scripts/local.py 启动本地 Docker 联调环境后，在后端根目录运行 `python3 scripts/demo_cards.py`，在管理页点击「刷新」。脚本通过开发接口提交 3 张学生证和 2 张校园卡示意图，人物和资料均为虚构。重复运行会将这 5 个演示账号重新置为待审核，便于再次演示。正常启动不会执行此脚本。
