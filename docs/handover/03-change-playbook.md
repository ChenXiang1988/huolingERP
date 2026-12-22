# 常见改动操作手册

> 目的：把“要改什么”落到具体文件，并给出最小验证闭环。  
> 前提：后端已从 Gradle 迁到 Maven（`./mvnw`）；自动化测试已有登录/鉴权冒烟基线（`AuthIntegrationTests`，见 [01-baseline.md](01-baseline.md)），业务测试仍缺；`bootTestRun` 的 H2 路线不可用；验证命令以 [01-baseline.md](01-baseline.md) 为准。  
> 详细规范请优先查 `docs/reference/development.md`（尤其是「权限模型」「SaaS 多租户」「数据权限」「数据访问规范」「单据开发的公共组件」「新增一个业务模块」）。

## 0. 每次改动前的准备

1. 新终端设置 JDK 21：`$env:JAVA_HOME = 'C:\Users\MartinCX\java\jdk-21.0.13.1+2'`。
2. 先看 `git status --short`。本次接手时工作区已有一个未跟踪的 `AGENTS.md`，不要误删或覆盖它；改代码前确认当前分支和未提交改动。
3. 先定位改动对应的菜单、权限字符串、后端 Controller/Service/Mapper 和前端页面，不要从全库功能说明开始通读。
4. 明确验证方式：纯前端可跑构建和开发服务器；后端改动需要 PostgreSQL 临时库（流程见基线文档），否则只能编译无法验证运行行为。

## 1. 改一个已有后端接口/业务逻辑

按这条链定位：

1. **Controller**：`huoling-modules/huoling-<模块>/src/main/java/.../modules/<模块>/controller/*Controller.java`  
   看 `@RequestMapping` 路径、`@PreAuthorize("@ss.hasPerm('...')")`、`@Validated(Create.class/Update.class)`、`@OperLog`。
2. **Service**：同模块 `service/` 下的具体类（通常不是接口 + Impl）。这里承载业务校验、主数据引用、状态流转、跨模块 Service 调用。
3. **数据访问**：同模块 `mapper/` 与 `src/main/resources/mapper/<模块>/*.xml`。单表简单条件查询可能用 `Wrappers`；复杂 JOIN、统计、批量写入在 XML 中。
4. **请求/响应模型**：`dto/`、`entity/`、返回的 `R<T>` / `PageResult<T>`；检查校验分组和只读字段。
5. **前端**：`huoling-web/src/api/<模块>/*.js`（路径对应后端）、对应 `views/<模块>/<页面>/index.vue` 与表单/抽屉组件；看请求解包、权限、列设置、i18n 文案。
6. **验证**：重启后端，登录后调用改动接口（注意 token 与权限字符串），再跑 `cd huoling-web; npm run build`。涉及列表/表单时启动 Vite 走一遍实际页面更稳妥。

样例路径见 [02-architecture.md](02-architecture.md) 的“客户管理”一节。

## 2. 加/改一个页面、菜单或按钮权限

通常要同时改：

- 前端页面：新增 `huoling-web/src/views/<模块>/<页面>/index.vue`，接口放 `huoling-web/src/api/<模块>/`。
- 菜单数据：通过「系统管理 → 菜单管理」配置，或同步修改初始化数据中的 `sys_menu`。`sys_menu.type`：`M` 目录、`C` 菜单、`F` 按钮；菜单的 `component` 是相对 `src/views` 的路径（如 `scm/customer/index`），`perms` 是权限标识。
- 后端接口：每个需要保护的接口加 `@PreAuthorize("@ss.hasPerm('<同一权限标识>')")`，写操作加 `@OperLog`。
- 前端按钮：`v-perm="'<权限标识>'"` 或 `TableActions` 的 `perm`；不要只在前端隐藏而后端不校验。
- 角色授权：功能权限/菜单权限需在角色管理中分配；新菜单是否纳入租户套餐/功能模块目录也可能需要登记（`SysFeatureCatalog`，详见开发文档 SaaS 多租户与新增业务模块章节）。
- 语言包：界面文字、菜单标题按项目现有方式补充 `src/locales` / 后端 `i18n`；前端有 `npm run i18n:check` 可做静态检查（本次未单独执行）。

验证：用有权限和没权限的账号分别访问接口/页面；检查动态路由是否加载到；前端构建通过。若改了菜单位置，运行后登录重新拉取 `/auth/menus`（必要时重新登录）确认路由出现。

## 3. 给已有表/实体加字段

当前没有自动迁移框架，改动通常横跨：

1. 数据库：已有库需要手写一次性 `sql/<日期>_<说明>.sql`（可参考 `sql/20261201_remove_mobile_menu.sql` 的事务/校验风格）；同时把字段补到 `sql/init.sql` 的建表与种子语句。**`init.sql` 会删表重建，不能在有价值的库上执行。**
2. 后端实体：`entity/*.java`，继承 `BaseEntity` 的保持；注意 `@TableField`、JSON 只读、`tenant_id`、唯一约束、索引。
3. DTO/校验：需要前端提交或返回时改 `dto/` 或实体校验注解；新增/修改校验分组分别为 `Create` / `Update`。
4. Mapper/XML：检查列表查询列、详情、insert/update 是否显式列出字段（很多 XML 是手写列名，容易漏）；检索字段接入 `Searchable` / `search_key` 规则。
5. 前端：`views` 表单、列定义、列设置、导入导出模板、`api` 参数；金额/数量显示用 `utils/number.js`。
6. 验证：在一次性 PostgreSQL 上执行新库（`init.sql`）和已有库迁移各一次；启动后走新增/编辑/查询；若是主数据，检查引用删除保护和合并流程是否要登记新表。

## 4. 新增业务表或跨模块功能

- 新业务模块的完整脚手架步骤见 `docs/reference/development.md` 的「新增一个业务模块」：根 `pom.xml` 的 `<modules>` 登记模块、新建模块 `pom.xml`（继承根父工程并声明项目依赖）、`huoling-admin/pom.xml` 引入、`controller/service/mapper/entity/dto`、mapper XML、前端 api/views、菜单权限。
- 新表必须考虑：
  - `tenant_id BIGINT NOT NULL DEFAULT 1`（SaaS 业务表）及含租户的唯一约束；
  - `dept_id` / `create_by`（若需要按部门/本人数据权限隔离）；
  - 索引（WHERE / JOIN / ORDER BY / 反向关联）；
  - 主数据引用时在对应 `XxxReferenceChecker` + `XxxRefMapper.xml` 登记，客户/供应商引用还要登记 `XxxPartnerMergeHandler` + `XxxMergeMapper.xml`；
  - 新租户需要的基础数据实现 `TenantInitializer`；
  - Flowable 表不要手工加进 `init.sql`，引擎负责创建。
- Java 代码只注入本模块 Mapper；跨模块读写调用所属模块 Service，契约放 `huoling-framework` 的接口中（如 `ExchangeRateProvider`、`UserLookup`）。跨模块只读 JOIN 可留 XML，写操作必须走所属模块 Service。新增跨模块 SQL 引用（`mapper/**/*.xml` 的 FROM/JOIN/UPDATE/INTO、`@DataPermission(table=...)`、跨模块 `<include refid="...">`）前，确认该模块 `pom.xml` 已直接或传递依赖表所属模块；CI 的「模块依赖检查」步骤执行 `python3 scripts/check_module_dependencies.py` 拦截新增违规。历史 87 条跨模块 SQL 违规已于 2026-12-22 全部清零，`scripts/module-dependency-baseline.txt` 只剩注释头（`violations=0 baseline=0 new=0`）；新增违规仍由 CI 拦截，应改为 `huoling-framework` 的 Provider/Contract（系统表展示名复用 `FlowIdentityProvider.getUserNames`、`UserLookup`、`DeptLookup` 等只读契约）或补充合法的模块依赖，不得把新违规写回基线。

验证：模块可编译、应用能启动、租户关闭/开启两种场景（至少检查 SQL）、权限账号差异、关键唯一性与删除保护。

## 5. 接入审批流或改单据状态

- 不要自己直接操作 Flowable 表或重复实现审批回归。先读 `docs/reference/development.md`「工作流」「单据开发的公共组件」。
- 常用组件：`framework/workflow/ApprovalFlow`、`ApprovalSupport`（提交/开始/撤回/结果监听），`framework/data/StatusTransitions`（带原状态条件的更新，防并发覆盖），`DetailLines`（明细行整体替换），`BizPeriodGuard`（期间锁，财务相关）。
- 流程定义由业务人员在流程中心设计并发布；Flowable 启动时自动创建/升级 `ACT_*` 表。
- 验证重点：未发布流程时的直接通过路径、提交/撤回/驳回/撤销、状态冲突、并发与审计记录。

## 6. 涉及权限、租户、数据权限的改动检查表

每项都要问：

- 新增接口有后端权限校验吗？权限字符串与 `sys_menu.perms` 一致吗？前端按钮/操作列加 `perm` 了吗？
- 查询的是租户表吗？是否有 `TenantContext`（请求/异步/定时任务）？是否绕过了租户插件（`TenantContext.isIgnore()`、手写 SQL、原生查询）？
- 需要按部门/本人隔离的查询标注 `@DataPermission` 了吗？同类自调用或写前校验是否要考虑 `DataPermissionContext`？
- 种子/迁移 SQL 是否需要 `tenant_id`？平台共享表是否应加入 `ignoreTables`？
- 有没有用 `tenantEnabled=false/true` 和不同角色做验证？内存缓存只适合单实例本地验证。

## 7. 前端 / 小程序改动

| 类型 | 基本步骤 | 验证 |
| --- | --- | --- |
| Web 页面/组件 | 改 `views` / `components` / `api` / `locales`；复用 `useTable`、`useColumns`、`useFormDrawer`、`useDict`、`useAction` 等 | `cd huoling-web; npm run build`；`npm run dev` 手工走页面和接口 |
| 样式/布局 | 遵循列表页 `table-page` / `table-card`、列宽由 `useColumns` 的 `scrollX` 生成等约定，见开发文档 1314–1330 行 | 构建 + 浏览器实际查看 |
| 小程序 | 先 `cd huoling-mp; npm install` 补齐缺失的 `@dcloudio/uni-app-plus`，再跑 `npm run build:mp-weixin` 等 | 当前尚未建立小程序基线，需单独验证 |

## 8. 改动完成的验证闭环

当前建议的最小闭环（按改动风险增减）：

1. 后端：设置 JDK 21，执行编译任务（如 `.\mvnw.cmd -B compile` 或 `.\mvnw.cmd -B -pl huoling-modules/huoling-<域> -am compile`）并通过；用 PostgreSQL 临时库启动 `.\mvnw.cmd -B -pl huoling-admin -am spring-boot:run`（或已有可用开发库）。
2. 调接口：`GET /api/auth/config` 确认服务起来了，登录拿 token，再调用改动的接口；检查成功和至少一个失败/无权限情况。
3. 前端：`cd huoling-web; npm run build` 通过；启动 `npm run dev` 实际点一遍改动页面和 `v-perm` 显示差异。
4. 数据：检查新增/修改后的数据库字段值、租户列、唯一性、相关联动单据（如库存/财务/审批）；若提供一次性迁移脚本，在已有库副本上验证一次。
5. 记录：把验证结果和新的坑同步回本目录。**`mvnw test` 目前只覆盖登录/鉴权冒烟，不要把它的绿色当作第 1–4 步的替代品。**
