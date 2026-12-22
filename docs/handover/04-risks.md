# 已知风险、文档差异与待确认问题

> 只列与接手修改相关的风险。标注“已验证”的是本次实测或源码/仓库事实；未验证的推断会明确写出。

## 1. 已验证的阻塞项

| 编号 | 风险 / 现象 | 证据 | 对修改的影响 | 建议 |
| --- | --- | --- | --- | --- |
| R1 | 文档宣称的 H2 免库启动不可用 | 2026-12-15 执行 `.\gradlew.bat bootTestRun` 激活 `dev`，连接 `localhost:5432` 返回 Connection refused，退出码 1；仓库没有 `src/test`、H2 配置或 H2 schema。2026-12-20 迁移到 Maven 后未恢复该路线 | 无法按免库方式一键启动后端；每个开发者要先准备 PostgreSQL（及缓存） | 已决定以 PostgreSQL 16 + Redis 7 为标准验证环境，用 `scripts/verify-local.ps1` 固化；不再把 H2 当作验证命令（见 05-verification-policy.md） |
| R2 | 自动化测试覆盖范围仍有限 | 2026-12-22 `huoling-admin/src/test` 下共有 16 个集成测试全部通过（Testcontainers 一次性 PostgreSQL 16 + `sql/init.sql`）：`AuthIntegrationTests` 4 个、`DashboardIntegrationTests` 1 个（Provider 取数卡片）、`EcomDisplayNameIntegrationTests` 2 个（订单日志/自动化待办显示名回填）、`WmsStockIntegrationTests` 4 个（手工出入库库存与成本、库存不足、非法单据类型、只读账号 403）、`FinSettlementIntegrationTests` 5 个（收款核销、超额核销被拒、非现金科目被拒、只读账号 403、收款生成借贷平衡凭证）；ecom 其它业务规则与 scm/ai/审批流/多租户仍无测试源码 | 测试绿灯只证明已覆盖路径，不证明全部业务规则；重构 ecom/scm/ai 等模块没有完整回归网 | 继续按风险逐步补业务测试（见 Issue #4）；每次改动仍手工走关键链路，不要引用 docs 里已不存在的测试类作为证据 |
| R3 | 开发文档包含过时/不存在的测试描述 | `docs/reference/development.md` 提到 `EcomTests`、`EcomProfitFinanceTests`、`ForecastEngineTest`、`AiDemoContracts` 等，对应文件/目录不存在（实测抽查 `huoling-admin/src/test/.../EcomTests.java`、`EcomProfitFinanceTests.java`、`huoling-ecom/src/test/java` 均为 False） | 按文档寻找测试会白费时间，也可能误以为已有覆盖 | 以源码和 `git ls-files` 为准；更新文档或标记这些段落 |
| R4 | `sql/init.sql` 破坏性执行 | 文件含 193 条 `DROP TABLE IF EXISTS`；本次初始化后 148 张表 | 误在有数据的库执行会丢数据 | 只在一次性/空库执行；改表时写单独的一次性迁移脚本，先备份/在副本验证 |
| R5 | 小程序依赖不完整 | `cd huoling-mp; npm ls --depth=0` 返回 `ELSPROBLEMS`，缺 `@dcloudio/uni-app-plus@3.0.0-5020620260917001` | 小程序构建/启动未验证，相关改动不能假定能构建 | 改移动端前先 `npm install`，然后执行其构建脚本并补基线 |
| R6 | 跨模块表引用的边界约束（历史遗留已清零） | `scripts/check_module_dependencies.py` 扫描 237 个 Mapper XML：199 处跨模块 SQL 引用、11 处跨模块 `@DataPermission`、3 处跨模块 `<include>`；2026-12-22 起 87 条历史违规全部清零，`scripts/module-dependency-baseline.txt` 只剩注释头 | 仍有大量跨模块只读引用，所属模块必须在 Maven 依赖闭包内；改表或重构模块边界时容易漏改 | 新增违规由 CI「模块依赖检查」拦截（退出码 1）；系统表展示名走 `FlowIdentityProvider.getUserNames` / `UserLookup` / `DeptLookup` 等只读契约，其它跨模块引用按 `docs/reference/代码冗余分析与优化方案.md` 用 Provider/Contract 或合法依赖解决 |

## 2. 需要留意但不一定是缺陷

| 项 | 说明 |
| --- | --- |
| 默认 JDK 是 17 | JDK 21 已装但 `JAVA_HOME` 指向 17；后端 Maven 构建要求 JDK 21（`maven.compiler.release=21`），Android 壳工程用 Gradle。新终端执行 `mvnw` 或 Gradle 前显式设置 `JAVA_HOME`，避免用错运行时。 |
| 配置默认值不一致 | `docs/reference/development.md` 第 39 行写本机 PostgreSQL 默认 `postgres / postgres`，而 `huoling-admin/src/main/resources/application-dev.yml` 源码默认用户名/密码是 `root / root`（`DB_USERNAME` / `DB_PASSWORD` 可覆盖）。接本机数据库时以实际配置和环境变量为准。 |
| 启动告警 | 本次启动日志有 MyBatis-Plus 对 `SysRoleDept`、`SysRoleMenu`、`SysTenantPackageMenu`、`SysUserRole` 等关联实体“无主键”的警告，以及 Spring Security 生成默认密码的警告；未观察到启动/登录失败。是否影响对应 Mapper 的 `*ById` 方法需后续按需检查。 |
| 文档与测试分离风险 | `docs/reference/development.md` 约 435 KB 且多处描述很细，可能与当前 commit 有偏差；README 还提到租户登录示例，但当前默认 `tenantEnabled=false`（`application.yml`）。以 `/auth/config` 返回值为准。 |
| 库规模 | `huoling-ecom` 有 982 个 Java 文件，近半后端代码；`huoling-web` 有 479 个 views 文件。不要默认通读，先按 Controller/路由/API 路径串链路。 |
| 未跟踪的 AGENTS.md | 本次工作开始时它已是未跟踪文件（`?? AGENTS.md`），不是本次创建的；后续不要无意覆盖、删除或提交它。 |

## 3. 待确认问题（建议在正式大改前确认）

1. **此前的业务测试/H2 资源是否被有意移除（私有化）？** 当前仓库只有 2026-12-20 新增的登录/鉴权冒烟测试；`docs/reference/development.md` 却引用大量旧业务测试类与 `huoling-admin/src/test/...`。如果原来有业务测试，是恢复那些测试资源还是接受只保留现有基线？
2. **（已决定）后端验证环境：** 使用一次性 Docker PostgreSQL 16 + Redis 7，已脚本化为 `scripts/verify-local.ps1`；只有明确不涉及缓存、会话、定时任务时才可用 `-UseMemoryCache` 快速验证。详见 [05-verification-policy.md](05-verification-policy.md)。
3. **许可口径以哪份为准？** `AGENTS.md` 写 GPL-3.0，而 `README.md` 末尾写“仅供作者本人学习和练习使用。不授权任何第三方使用、复制、修改或分发”。修改/分发前需要明确。
4. **AGENTS.md 是否应纳入版本控制并更新？** 目前未跟踪；如要我把这次接手文档入口加进它，需要你确认（本次未改）。
5. **是否允许补齐本地验证所需文件（例如 H2 测试配置、小程序依赖安装、测试脚手架）？** 这些会改变仓库内容，不属于只读分析；本次只完成验证和文档，没有修改业务代码。

## 4. 本次没有验证的内容

- 各业务模块的具体业务流程、财务数值正确性、审批流、平台对接和真实第三方接口；
- Redis 多实例/高可用、定时任务并发、租户开启/关闭的完整回归（单机 Redis 基础路径已由冒烟脚本验证）；
- Docker Compose 整栈、Docker 镜像构建与部署；
- 小程序构建/运行；
- 完整静态安全审计与性能压测。

这些需要后续按具体任务单独验证，不能从“应用能启动、登录成功”推导出来。
