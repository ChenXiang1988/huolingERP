# 货灵ERP 接手说明

> 快照时间：2026-12-22（构建工具已从 Gradle 迁移为 Maven；基础验证数据仍为 2026-12-15）  
> 范围：当前工作区 `D:\projrct\HL\code\ERP`，`main` 分支提交 `6d4df09`。  
> 用途：为后续接手定位、修改、验证代码提供起点。这是接手索引，不是完整架构审计；业务细节以源码为准。

## 先看结论

- **本地工具齐全，不需要安装软件。** JDK 21、Node 24、Maven Wrapper（`mvnw`，Maven 3.9.9）、Docker 和 `postgres:16` 镜像本机都有。
- **前端基线可用。** `huoling-web` 的生产构建通过，开发服务器和 `/api` 代理也能正常访问。
- **后端能在真实 PostgreSQL 上启动。** 用一次性 PostgreSQL 16（并验证了 Redis 7 缓存路径）启动 `bootRun`，登录和用户信息接口均通过。
- **文档宣称的 H2 免库验证方式在当前检出中不可用。** 原 Gradle 的 `bootTestRun` 会以 `dev` 配置尝试连接本机 PostgreSQL 并失败，迁移到 Maven 后没有恢复该路线。H2 免库启动所需的 H2 数据源、schema 与测试资源配置仍不存在。
- **已有集成测试基线。** 2026-12-22 `huoling-admin/src/test` 下共 16 个集成测试全部通过（Testcontainers 一次性 PostgreSQL 16 + `sql/init.sql`）：`AuthIntegrationTests` 4 个（`/auth/config`、管理员登录、`/auth/info`、`/auth/menus`、错误密码、未登录 401）、`DashboardIntegrationTests` 1 个（首页经营卡片经 Provider 取数）、`EcomDisplayNameIntegrationTests` 2 个（订单操作日志创建人、自动化待办处理人显示名回填）、`WmsStockIntegrationTests` 4 个（手工出入库库存与成本、库存不足、非法单据类型、只读账号 403）、`FinSettlementIntegrationTests` 5 个（收款核销、超额核销被拒、非现金科目被拒、只读账号 403、收款生成借贷平衡凭证）。详见 [01-baseline.md](01-baseline.md) 第 4 节。

已确定并固化的验证口径见 [05-verification-policy.md](05-verification-policy.md)：后端以 PostgreSQL 16 + Redis 7 为标准验证环境，最小门禁是 `./scripts/verify-local.ps1`；它不能替代业务规则测试，测试按风险分级补齐。

## 文档导航

| 文档 | 什么时候看 |
| --- | --- |
| [01-baseline.md](01-baseline.md) | 想复现本地构建/启动、了解实测结果和本机注意事项 |
| [02-architecture.md](02-architecture.md) | 想快速了解模块边界、请求链路、关键框架约定 |
| [03-change-playbook.md](03-change-playbook.md) | 接到具体改动时，按改动类型查需要碰哪些文件 |
| [04-risks.md](04-risks.md) | 动手前看已知风险、文档与现实的差异、待确认问题 |
| [05-verification-policy.md](05-verification-policy.md) | 已确定的后端验证方式、测试策略和验证命令 |
| [06-release-workflow.md](06-release-workflow.md) | 复核 release.yml 的 Maven 构建、Release 资产与 ghcr 多架构镜像发布链路 |
| [../reference/development.md](../reference/development.md) | 现有详细开发文档，功能与约定描述很全，但有部分过时内容 |

## 接手前必读

1. **先切换本次命令的 JDK 21。** 本机 `JAVA_HOME` 默认指向 JDK 17，JDK 21 位于 `C:\Users\MartinCX\java\jdk-21.0.13.1+2`。PowerShell 中先执行：  
   `$env:JAVA_HOME = 'C:\Users\MartinCX\java\jdk-21.0.13.1+2'`  
   Gradle/Maven 配置都要求 Java 21，但默认 `java -version` 仍是 17，不要被误导。

2. **`sql/init.sql` 是破坏性初始化脚本。** 它包含 193 条 `DROP TABLE IF EXISTS`，已验证会创建 148 张业务表。只允许在空库或一次性本地库执行，禁止对需要保留数据的库执行。

3. **测试通过只代表已覆盖的部分。** `./mvnw test` 现在会实际运行 16 个集成测试（需要 Docker 与 `postgres:16` 镜像）：登录/鉴权、Dashboard Provider 取数、WMS 手工出入库库存/成本、FIN 收款核销/凭证生成、电商显示名回填；ecom 其它业务规则与 scm/ai/审批流/多租户等仍缺测试，不代表全部业务被验证过。改动后仍需编译、启动、调用改动接口和前端构建验证；能补对应测试时优先补测试。

4. **功能权限、数据权限、多租户是三套不同机制。** 接口用 `@PreAuthorize("@ss.hasPerm('...')")`，前端按钮用 `v-perm`，租户过滤由 MyBatis-Plus 租户插件自动追加，数据权限用 `@DataPermission`。新增或修改列表/查询时要逐一考虑，尤其不要绕过租户条件。

5. **常见业务改动通常跨多层。** 后端 Controller → Service → Mapper/XML，前端 API → 页面/组件，再加菜单 `sys_menu` 的权限标识；涉及表结构时目前没有 Flyway/Liquibase，需要同时维护 `sql/init.sql` 和已有库的一次性 SQL。详见改法手册。

6. **仓库很大，`huoling-ecom` 占后端近一半。** 约 2126 个 Java 源文件、15.2 万行；web 约 898 个 vue/js 文件、13.0 万行；小程序另有 87 个文件、0.88 万行。不要一开始通读全库，先按改动范围追链路。

## 建议阅读顺序

1. 本文 → [01-baseline.md](01-baseline.md)（知道本机怎么跑、哪些已验证）
2. [02-architecture.md](02-architecture.md)（建立模块和链路地图）
3. `docs/reference/development.md` 的「权限模型」「SaaS 多租户」「数据权限」「数据访问规范」「新增一个业务模块」等章节
4. 遇到具体任务时查 [03-change-playbook.md](03-change-playbook.md) 并选择对应源码阅读

## 当前验证缺口

已在 2026-12-15 验证：前端生产构建、Vite 开发服务器、`/api` 代理、后端连接临时 PostgreSQL 启动、`admin` 登录、`/auth/info`、`/auth/menus`、Flowable 自动建表。

尚未验证：业务模块的自动化测试（目前只有登录/鉴权冒烟）、小程序构建（本机 `huoling-mp` 的 `node_modules` 缺一个依赖）、各业务模块的实际业务流程，以及 Docker Compose 整栈。

`scripts/verify-local.ps1` 的默认完整模式已在本机通过（一次性 PostgreSQL 16 + Redis 7 + 后端 18080 + 登录/接口 + 前端构建）；`-UseMemoryCache -SkipWebBuild` 的轻量模式也通过。Redis 基础路径已包含在完整模式内。

## 维护约定

后续每次实际修改后，请同步更新相关手册；如果验证路径或“文档 vs 实际”的结论发生变化，更新 [01-baseline.md](01-baseline.md) 和 [04-risks.md](04-risks.md)。本目录是接手入口，详细功能说明仍维护在 `docs/reference/development.md`。
