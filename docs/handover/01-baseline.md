# 本地基线与验证手册

> 实测日期：2026-12-15；操作系统：Windows 11 10.0.26300；工作目录：`D:\projrct\HL\code\ERP`。  
> 本文中的“已实测”只代表当次本地基线，不代表业务功能全部正确。

## 1. 本机环境（已验证）

| 项 | 状态 |
| --- | --- |
| JDK | JDK 17.0.14 在 `PATH` 且是默认 `JAVA_HOME`；**JDK 21.0.13.1（Temurin）已安装在** `C:\Users\MartinCX\java\jdk-21.0.13.1+2`，`javac` 也是 21 |
| Node / npm | Node `v24.15.0`、npm `11.12.1`，满足 `huoling-web` 的 Vite 7.3.7 与 vue-i18n 11.4.12 引擎要求 |
| Maven | 后端使用 Maven Wrapper（`mvnw` / `mvnw.cmd`，Maven `3.9.9`）；本机 `~/.m2/wrapper` 中已有该发行包。`mvnw.cmd -v` 在 JDK 21 下成功。Android 壳工程 `huoling-mp/android` 沿用 Gradle Wrapper |
| Docker | Docker Desktop 29.9.2 已安装；验证前未运行，验证时启动后可用，验证结束已恢复停止 |
| 数据库镜像 | 本机已有 `postgres:16` 镜像；数据库未安装为本机服务 |
| 磁盘 / 内存 | D 盘可用约 403 GB；内存约 31.7 GB |
| Python / 其他 | 本阶段未使用 |

没有需要用户安装的软件。真正卡住验证的是项目当前检出的测试/H2 资源缺失，而不是工具缺失。

## 2. 已实测的项目基线

### 2.1 前端生产构建：通过

在 `huoling-web` 执行：

```powershell
npm run build
```

结果：`vite build` 成功，约 27.26 秒；`dist` 约 8.8 MB、1188 个文件。`npm ls --depth=0` 成功。

### 2.2 前端开发服务器与代理：通过

在 `huoling-web` 执行 `npm run dev -- --host 127.0.0.1`，Vite 7.3.7 约 336 ms 就绪：

- `GET http://127.0.0.1:5173/` → HTTP 200，页面含 `<div id="app">` 和 `/src/main.js`；
- `GET http://127.0.0.1:5173/api/auth/config` → HTTP 200，`R.code=200`，说明 Vite 的 `/api` 代理能转发到后端。

注意：在 DSH 沙箱里直接运行 Vite 时，esbuild 子进程可能报 `spawn EPERM`；本次最终用允许子进程的权限运行。普通本机终端不需要这个特殊处理。

### 2.3 后端真实启动、登录：通过（使用真实 PostgreSQL）

验证方式不是文档里的 `bootTestRun`（H2 路线当前不可用），而是：

1. 用 `postgres:16` 启动一次性容器，仅监听 `127.0.0.1:15432`，把 `sql/init.sql` 挂载为初始化脚本；
2. 初始化完成后确认：148 张表、`sys_user` 2 行、`admin` 存在、`sys_role` 8 行；
3. 用环境变量将 `bootRun` 指向该临时库，并使用内存缓存：

```powershell
$env:JAVA_HOME = 'C:\Users\MartinCX\java\jdk-21.0.13.1+2'
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:15432/huoling_erp'
$env:DB_USERNAME = 'huoling'
$env:DB_PASSWORD = '<临时数据库密码>'
$env:HUOLING_CACHE_TYPE = 'memory'
$env:HUOLING_ECOM_DEMO_DATA = 'false'
.\mvnw.cmd -B -pl huoling-admin -am spring-boot:run
```

结果：约 12.3 秒启动成功，Spring Boot 4.1.1，Tomcat 8080，context path `/api`；Hikari 连上 PostgreSQL；Flowable 自动创建 30 张 `act_*` 表。启动后有 MyBatis-Plus 关联实体无主键告警和 Spring Security 生成默认密码告警，但服务正常。

接口验证：

- `GET /api/auth/config` → HTTP 200，`code=200`，`captchaMode=OFF`、`tenantEnabled=false`、`demoMode=false`、`passwordMinLength=8`；
- `POST /api/auth/login`，请求体 `{"username":"admin","password":"admin123"}` → HTTP 200，`code=200`，返回 `token`（不记录令牌内容）和 `passwordExpired`；
- 携带 `Authorization: Bearer <token>` 调用 `GET /api/auth/info`、`GET /api/auth/menus` → HTTP 200，`code=200`，`/auth/menus` 返回 11 个顶级菜单。

验证结束后已关闭前端、后端，删除临时容器和密码文件，停止 Docker Desktop；端口 8080、5173、15432、16379 均已释放。

**脚本化复验（2026-12-15）：** 在 Windows PowerShell 5.1 下运行 `scripts/verify-local.ps1` 默认完整模式通过：一次性 PostgreSQL 16 + Redis 7 → `bootRun` 在 18080 启动 → `admin` 登录及 `/auth/config`、`/auth/info`、`/auth/menus` 通过 → 前端构建通过 → 自动清理。`-UseMemoryCache -SkipWebBuild` 轻量模式也通过。后续标准入口以脚本为准。

## 3. 文档中的 H2 路线：当前失败

`README.md`、`AGENTS.md`、`docs/reference/development.md` 和原 `huoling-admin/build.gradle` 都声称 `bootTestRun` 使用 H2 内存库和内存缓存，但当前检出实际：

- 在 Gradle 时期执行 `.\gradlew.bat bootTestRun --console=plain` 时激活的是 `dev` profile；
- 启动走到 Hikari/Flowable 初始化时连接 `localhost:5432` 被拒绝，任务失败（退出码 1，约 11 秒）；
- 没有 `huoling-admin/src/test`、`src/test/resources` 或任何 `application-test.yml`；
- 原 `huoling-admin/build.gradle` 仅有 `testRuntimeOnly libs.h2`，没有找到 H2 的 JDBC URL、schema 初始化脚本或内存缓存配置；迁移后的 `huoling-admin/pom.xml` 同样只有 `test` 范围的 `h2` 依赖；
- 原 `settings.gradle` 虽然引入 foojay JDK 工具链解析，但这与测试数据源配置无关。

**结论：不是本机缺 H2 软件，而是项目当前提交缺少让它用 H2 启动的配置/资源。** 在恢复测试资源或补齐配置前，请使用真实 PostgreSQL 路线验证后端。不要在不明就里的情况下把 `bootTestRun` 失败当作环境问题反复重装软件。

## 4. 自动化测试现状

- **2026-12-20 测试基线**：`huoling-admin/src/test/java/com/huoling/erp/` 下已有 `AuthIntegrationTests`（4 个用例）与 `BusinessIntegrationTestSupport`。测试通过 Testcontainers 启动一次性 `postgres:16`、拷贝导入 `sql/init.sql`，以 `@SpringBootTest(RANDOM_PORT)` 启动真实应用，覆盖 `/auth/config`、管理员登录、`/auth/info`、`/auth/menus`、错误密码被拒、未登录访问返回 401；缓存用内存实现，`huoling.job.enabled=false`，不自动生成演示数据。
- **2026-12-20 业务集成测试**：
  - `WmsStockIntegrationTests`（4 个用例）：手工其他入库确认后库存数量增加、移动加权单位成本为录入成本价；手工其他出库确认后库存减少且单位成本保持；出库数量超过可用库存被拒（code≠200、提示「库存不足」、单据仍为 DRAFT）；手工入库使用采购类型被拒；只读账号 `test` 创建入库单返回 403。
  - `FinSettlementIntegrationTests`（5 个用例）：手工应收单收款核销后单据为已核销、已核销金额=100、收款单为 APPROVED 且再次确认被拒（非草稿）；核销金额超过未核销金额被拒；非现金/银行科目被拒；只读账号新建收款返回 403；已生效收款生成借贷平衡凭证（现金科目借 120 / 应收账款贷 120，总计相等）且不重复生成。
- 运行方式：`./mvnw -B clean package`（测试阶段自动执行，需本机 Docker 可拉取/已有 `postgres:16` 镜像，不依赖本机已装 PostgreSQL）；也可 `./mvnw -B -pl huoling-admin -am test -Dtest=WmsStockIntegrationTests,FinSettlementIntegrationTests -Dsurefire.failIfNoSpecifiedTests=false` 单独运行。
- 2026-12-20 实测：`mvnw -B clean package` 全量构建成功，`huoling-admin` 共 13 个集成测试全部通过（0 失败 / 0 错误）：`AuthIntegrationTests` 4 个、`WmsStockIntegrationTests` 4 个、`FinSettlementIntegrationTests` 5 个；生成对应 `huoling-admin/target/surefire-reports/TEST-*.xml`。
- **2026-12-22 测试补充**：新增 `DashboardIntegrationTests`（1 个，首页经营卡片经 Provider 取数）与 `EcomDisplayNameIntegrationTests`（2 个：订单操作日志的创建人、自动化待办的处理人显示名回填，覆盖有账号、空用户、不存在的用户）。`mvnw.cmd -B -pl huoling-admin -am test` 实测 16 个集成测试全部通过（0 失败 / 0 错误）：`AuthIntegrationTests` 4、`DashboardIntegrationTests` 1、`EcomDisplayNameIntegrationTests` 2、`FinSettlementIntegrationTests` 5、`WmsStockIntegrationTests` 4。
- 覆盖范围包括登录/鉴权冒烟、WMS 手工出入库与库存/成本、FIN 收款核销与凭证生成的成功与失败分支；`docs/reference/development.md` 提到的 `EcomTests`、`EcomProfitFinanceTests`、`AiDemoContracts`、`ForecastEngineTest` 等 ecom/scm/ai 业务测试在当前检出中仍不存在，文档中“测试 …”的表述大多已经过时。

因此：**不要用 `./mvnw test` 的绿色结果证明业务全部正确。** 当前自动化测试覆盖登录/鉴权、Dashboard Provider 取数、WMS 库存/成本、FIN 收款核销/凭证生成，以及电商显示名回填；ecom 其它业务规则与 scm/ai/审批流/多租户仍需按风险补齐测试或手工调用接口验证；重要业务改动应先补齐对应测试。

## 5. 可重复的本地验证步骤

**推荐直接用脚本：** `./scripts/verify-local.ps1` 会自动完成下面的临时数据库/Redis 启动、后端启动、登录与接口验证、前端构建和清理。脚本的覆盖范围与选项见 [05-verification-policy.md](05-verification-policy.md)。下面是手工理解/排查用的等价步骤。

1. 每次新 PowerShell 先设置 `$env:JAVA_HOME = 'C:\Users\MartinCX\java\jdk-21.0.13.1+2'`。
2. 准备一次性 PostgreSQL 16。可用 Docker Desktop 或本机 PostgreSQL；先用项目自带的 `sql/init.sql` 初始化**空库**。示例（临时容器、无命名数据卷，结束后删除；替换 `<临时强密码>`）：

   ```powershell
   docker run -d --name huoling-dev-pg `
     -e POSTGRES_USER=huoling -e POSTGRES_DB=huoling_erp -e 'POSTGRES_PASSWORD=<临时强密码>' `
     -p 127.0.0.1:15432:5432 `
     -v "D:/projrct/HL/code/ERP/sql/init.sql:/docker-entrypoint-initdb.d/01-init.sql:ro" postgres:16
   ```

   等初始化真正完成：`docker exec huoling-dev-pg psql -U huoling -d huoling_erp -tAc "SELECT count(*) FROM sys_user WHERE username='admin';"` 返回 1 再启动后端。`pg_isready` 可能在初始化数据写入前就已经可用。
3. 设置第 2.3 节的数据库环境变量，执行 `.\mvnw.cmd -B -pl huoling-admin -am spring-boot:run`。如用真实 Redis，可不设 `HUOLING_CACHE_TYPE=memory`；内存缓存只适合本地单实例验证。`HUOLING_ECOM_DEMO_DATA=false` 用于跳过演示数据（本次验证采用）。
4. 另开终端运行前端：`cd huoling-web; npm run dev -- --host 127.0.0.1`，访问 `http://127.0.0.1:5173`。
5. 验证完成后关闭 Gradle/Java、Vite 和临时数据库容器，删除临时密码文件。

**警告：** 上述数据库必须是专用的一次性库。`sql/init.sql` 会删除并重建表，绝不能指向有价值的数据。

## 6. 小程序环境备注

`huoling-mp` 的 `npm ls --depth=0` 返回 `ELSPROBLEMS`，缺少 `@dcloudio/uni-app-plus@3.0.0-5020620260917001`（`package.json` 和 `package-lock.json` 中有该依赖，`node_modules` 中没有）。本次未安装/构建小程序。后续要动移动端时，先在 `huoling-mp` 执行 `npm install` 补齐依赖，再执行其 `build:mp-weixin` / `build:h5` / `build:app` 脚本，并单独验证。
