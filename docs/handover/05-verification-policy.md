# 验证与测试策略（决定记录）

> 决定日期：2026-12-15。背景见 [01-baseline.md](01-baseline.md) 与 [04-risks.md](04-risks.md)：当时仓库没有测试源码，文档中的 H2 免库验证路径也不可用。用户授权由接手方确定后续验证与测试口径。2026-12-20 已新增登录/鉴权冒烟测试基线（`AuthIntegrationTests`，Testcontainers 一次性 PostgreSQL 16），下列策略继续适用。

## 1. 后端验证方式：以真实 PostgreSQL 16 为准

**决定：**

- 后端运行时验证统一使用 **PostgreSQL 16**。项目的 SQL、Flowable 建表和现有配置都是按 PostgreSQL 编写的；当前没有可用的 H2 schema / 测试配置。
- 完整冒烟默认同时启动 **Redis 7**，让缓存、会话等路径走真实 Redis。
- 仅当改动明确不涉及缓存、会话、定时任务且只需要快速检查时，才用 `-UseMemoryCache` 切到内存缓存；这种情况要在交付说明里写明“未验证 Redis 路径”。
- 在真正补齐 H2 配置、schema 并验证通过之前，**不再把 `bootTestRun` / H2 当作验证命令**。文档里相关的过时描述以接手文档为准；不要在业务改动里顺手切回 H2。
- 本地数据库必须是一次性的：用 Docker 临时容器导入 `sql/init.sql`，随机密码，不挂持久化数据卷，不连接任何有价值的库。验证后删除容器和临时文件。

**为什么不用 H2：** H2 只是 `testRuntimeOnly` 依赖；没有 H2 数据源、没有建表脚本、没有测试资源。要恢复它需要重建并持续维护兼容 PostgreSQL 的 schema，成本明显高于用本机已有的 PostgreSQL；而且当前没有测试可迁移。

## 2. 最小验证门禁：可重复的冒烟脚本

已新增 [scripts/verify-local.ps1](../../scripts/verify-local.ps1)，每次改动后用同一入口验证：

```powershell
./scripts/verify-local.ps1                    # 完整模式：PostgreSQL + Redis + 后端启动 + 登录/接口 + 前端构建
./scripts/verify-local.ps1 -SkipWebBuild      # 只改后端时可用
./scripts/verify-local.ps1 -UseMemoryCache    # 只需快速冒烟，不涉及缓存/会话/定时任务时
```

脚本会：

1. 检查 JDK 21、Docker、端口（默认后端 18080、PostgreSQL 15432、Redis 16379；可用 `-ServerPort`、`-PgPort`、`-RedisPort` 覆盖）；
2. 启动一次性 `postgres:16`，挂载 `sql/init.sql`，等 `admin` 种子用户就绪；
3. 启动一次性 `redis:7-alpine`（除非 `-UseMemoryCache`）；
4. 用临时数据库和 Redis 环境变量运行 `./mvnw -B -pl huoling-admin -am spring-boot:run`，轮询 `GET /api/auth/config`；
5. 用 `admin / admin123` 登录，验证 `GET /api/auth/info` 和 `GET /api/auth/menus`；
6. 执行 `huoling-web` 的 `npm run build`（除非 `-SkipWebBuild`）；
7. 无论成功或失败都停止后端、删除本次创建的容器并清理环境变量；失败时保留日志目录并打印位置。

**它能证明：** 编译与启动、数据库 schema 初始化、Redis/数据库连接、管理员登录、基础鉴权链路、前端可构建。

**它不能证明：** 具体业务规则正确、页面交互、审批/财务/库存联动、并发幂等、权限矩阵、数据迁移正确。涉及这些必须另做下面的针对性验证。

环境提示：

- 先启动 Docker Desktop。脚本不会自动启动/停止 Docker Desktop。
- 本机默认 `JAVA_HOME` 是 17；脚本会优先使用参数/环境中的 JDK 21，并在 `$env:USERPROFILE\java\jdk-21*` 中查找。也可显式传入 `-JavaHome`。
- 如果 15432/16379/18080 被占用，用参数换端口，不要杀掉无关进程。
- 在 DSH 会话里运行 Gradle/Vite 可能需要放宽沙箱权限；普通本机终端不需要。
- 脚本为纯 ASCII、兼容 Windows PowerShell 5.1（本机未装 pwsh 7，实测宿主是 Windows PowerShell 5.1）。若执行策略阻止直接运行，使用：`powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\verify-local.ps1`。

## 3. 测试补强策略：按风险分级，不空等、也不假装有测试

**决定：不批量恢复文档里提到但当前仓库不存在的旧测试。** 那些测试的源码和配置都不在版本库中，无法判断它们与当前代码的一致性；先建立上面最小自动化门禁，再把测试补在真正要改的地方。

后续每个需求按风险执行：

| 级别 | 典型改动 | 最低要求 |
| --- | --- | --- |
| **A：低风险** | 文案、样式、无行为变化的整理、只读页面微调 | 冒烟脚本通过（前端有改动不能跳过构建）；实际打开改动页面/调用改动接口确认 |
| **B：一般业务逻辑或接口** | 普通 CRUD、查询条件、导入导出、新页面/菜单 | A 级要求 + 在本次改动中补充可重复的针对性验证（能写成自动化测试的写成测试；暂时不能的，至少把接口/服务级验证脚本或可复现步骤加入仓库），覆盖成功与一个失败/无权限分支 |
| **C：高风险** | 库存数量/成本、财务金额与凭证、结算与核销、审批状态、权限/数据权限/多租户、表结构/数据迁移、并发/幂等、关键集成 | **必须有可重复的自动化测试**覆盖核心规则和失败路径；测试基础设施不足时，先把该处测试基线补齐，再做业务改动。不能用冒烟脚本或纯手工点页面代替 |

补充约定：

- 新测试的数据库仍以 **PostgreSQL 16** 为准，不回到未经验证的 H2；测试必须使用独立的一次性库/租户，不能碰开发库或生产数据。
- 测试基础设施在第一次需要它的改动中建立即可，不需要现在重写全套测试；如果某次需要但环境不允许，明确记录为阻塞，不把未验证说成已验证。
- 每次交付说明必须写清：运行了什么命令、结果如何、哪些路径没验证、若不通过如何回退或复现。
- 接口或数据结构改动需要同步检查前端 API 调用、权限字符串、i18n 和 `sql/init.sql`；详细改法见 [03-change-playbook.md](03-change-playbook.md)。

## 4. 日常验证闭环

1. 开始改：确认分支和工作区；按 [03-change-playbook.md](03-change-playbook.md) 定位链路。
2. 改完：运行 `./scripts/verify-local.ps1`（按改动决定是否加 `-SkipWebBuild` 或 `-UseMemoryCache`）。
3. 针对性验证：按上表补本次业务验证；高风险项必须有自动化测试。
4. 提交：只暂存本次相关文件；交付说明写清验证命令与结果。
5. 若发现新的坑或脚本/环境失效：同步更新本目录文档和脚本。

## 5. 当前状态

- **已完成（2026-12-15）：** `scripts/verify-local.ps1` 默认完整模式通过：真实 PostgreSQL 16 + Redis 7 + `bootRun`（18080）+ 登录及核心接口 + 前端构建 + 自动清理；`-UseMemoryCache -SkipWebBuild` 轻量模式也通过。脚本首次验收暴露并修复了两个环境时序/兼容问题：Windows PowerShell 5.1 脚本编码，以及 PostgreSQL 初始化临时服务到正式 TCP 服务的切换等待。
- **已迁移（2026-12-20）：** 后端构建工具由 Gradle 全部切到 Maven Wrapper（`mvnw` / `mvnw.cmd`，Maven 3.9.9），`scripts/verify-local.ps1` 的后端启动命令改为 `mvnw.cmd -B -pl huoling-admin -am test-compile spring-boot:run`；Android 壳工程 `huoling-mp/android` 保留 Gradle。
- **已新增（2026-12-20）：** `huoling-admin/src/test/java/com/huoling/erp/` 下已有 `AuthIntegrationTests`（4 个）、`WmsStockIntegrationTests`（4 个）与 `FinSettlementIntegrationTests`（5 个），共用 `PostgresIntegrationTestSupport`（Testcontainers 启动一次性 PostgreSQL 16 并导入 `sql/init.sql`）与 `BusinessIntegrationTestSupport`（真实 HTTP + 登录令牌）。覆盖登录/鉴权冒烟、WMS 手工出入库库存与成本/库存不足/非法单据类型/只读账号 403、FIN 收款核销/超额核销被拒/非现金科目被拒/只读账号 403/收款生成借贷平衡凭证；`./mvnw -B clean package` 实测 13/13 通过并生成各测试类 surefire 报告。ecom/scm/ai/审批流/多租户业务测试仍按风险逐步补（Issue #4）。
- **已补充（2026-12-22）：** 新增 `DashboardIntegrationTests`（1 个，首页经营卡片经 Provider 取数）与 `EcomDisplayNameIntegrationTests`（2 个，订单操作日志创建人、自动化待办处理人显示名回填，覆盖空用户与不存在的用户）；`mvnw.cmd -B -pl huoling-admin -am test` 实测 16/16 通过。ecom 其它业务规则与 scm/ai/审批流/多租户业务测试仍按风险逐步补（Issue #4）。
- **已新增（2026-12-20）：** 模块依赖检查脚本 `scripts/check_module_dependencies.py` 与基线 `scripts/module-dependency-baseline.txt`，解析各模块 `pom.xml` 直接/传递依赖与 Mapper XML 的 FROM/JOIN/UPDATE/INTO、`@DataPermission(table)`、跨模块 `<include refid>`；CI 后端 job 已增加「模块依赖检查」步骤（`python3 scripts/check_module_dependencies.py`）。当前 237 个 Mapper XML、199 处跨模块 SQL 引用、11 处跨模块 DataPermission、3 处跨模块 include；87 条历史违规已于 2026-12-22 全部清零（基线文件只剩注释头，`violations=0 baseline=0 new=0`、退出码 0），新增违规仍以退出码 1 拦截。
- **已完成（2026-12-15）：** 接手文档与脚本已放在独立分支 `chore/handover-baseline` 并推送到 `origin`，写入流程验证通过；只提交了本次新增文档与脚本，没有修改业务代码，没有把原有未跟踪的 `AGENTS.md` 混入提交。该分支等待审阅/合并。
- 第一次真正的业务修改到来时，再按风险等级决定测试补齐范围。
