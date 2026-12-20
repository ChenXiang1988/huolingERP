# 架构与模块地图

> 依据：根 `pom.xml`、各模块 `pom.xml`、关键框架源码和本次运行结果（2026-12-15 基线；2026-12-20 构建已从 Gradle 迁到 Maven，模块依赖不变）。

## 1. 仓库规模

| 范围 | 规模 |
| --- | --- |
| 后端 Java | 2126 个文件，约 152,495 行（排除 `huoling-mp` 与构建产物） |
| 后端分层 | `*Controller.java` 161 个、`*Service.java` 245 个、`*Mapper.java` 289 个、Mapper XML 474 个；没有 `ServiceImpl.java`，Service 以具体类为主 |
| `huoling-web/src` | 898 个 `.vue` / `.js` 文件，约 129,537 行；`views` 479 个文件、`api` 87 个文件 |
| `huoling-mp/src` | 87 个 `.vue` / `.js` 文件，约 8,813 行 |
| 数据库 | `sql/init.sql` 约 13,550 行、840 KB、193 条 `DROP TABLE`；本次初始化后 148 张表，Flowable 启动后额外创建 30 张 `act_*` 表 |

## 2. 模块职责与代码量

| 模块 | Java 文件 | 职责（结合源码包与 docs/reference/development.md） |
| --- | ---: | --- |
| `huoling-common` | 16 | 通用层：`R`、`PageResult`、`BaseEntity`、`TreeEntity`、异常、工具类、`Create`/`Update` 校验分组 |
| `huoling-framework` | 128 | 安全与 JWT、会话、权限、数据权限、多租户、缓存、日志、上传、定时任务、工作流/组织/财务等跨模块接口 |
| `huoling-modules/huoling-system` | 191 | 登录、用户、部门、角色、菜单、字典、租户、参数、打印、附件、通知、第三方集成 |
| `huoling-modules/huoling-monitor` | 17 | 在线用户、登录/操作日志、服务与缓存监控、定时任务 |
| `huoling-modules/huoling-workflow` | 68 | Flowable 8 流程中心、待办审批、流程模型 |
| `huoling-modules/huoling-dashboard` | 9 | 首页工作台与待办汇总 |
| `huoling-modules/huoling-wms` | 161 | 仓库、库位、物料、出入库、调拨、盘点、库存、成本流水 |
| `huoling-modules/huoling-scm` | 165 | 客户、供应商、采购订单、销售出库、退货、价格、进销存单据 |
| `huoling-modules/huoling-fin` | 294 | 科目、凭证、应收应付、结算、资金、资产、成本、预算、账表 |
| `huoling-modules/huoling-ecom` | 982 | 跨境电商：店铺、在线商品、平台订单、履约、FBA/海外仓、结算、广告、客服、补货、利润分析等；仓库近一半的 Java 代码在这里 |
| `huoling-modules/huoling-ai` | 94 | 大模型客户端、AI 配置/用量、问数、智能录入、数据整理、报告 |
| `huoling-admin` | 1 | 启动类 `HuolingErpApplication`、配置文件、打包入口 |

另外：`huoling-web` 是 Vue 3 + Vite + Ant Design Vue；`huoling-mp` 是 uni-app（微信小程序 + 安卓）；`sql/` 是初始化与一次性脚本；`docker/` 是 PostgreSQL + Redis + 后端 + Nginx 的 Compose 部署。

## 3. 模块依赖（来自各模块 pom.xml，与原 build.gradle 一致）

箭头 `A --> B` 表示 A 直接依赖 B：

```mermaid
graph TD
  admin[huoling-admin] --> system[huoling-system]
  admin --> monitor[huoling-monitor]
  admin --> workflow[huoling-workflow]
  admin --> dashboard[huoling-dashboard]
  admin --> wms[huoling-wms]
  admin --> scm[huoling-scm]
  admin --> fin[huoling-fin]
  admin --> ai[huoling-ai]
  admin --> ecom[huoling-ecom]
  system --> framework[huoling-framework]
  monitor --> system
  dashboard --> monitor
  workflow --> framework
  wms --> framework
  ai --> framework
  scm --> wms
  fin --> scm
  fin --> wms
  ecom --> fin
  ecom --> scm
  ecom --> wms
  framework --> common[huoling-common]
```

根 `pom.xml` 的 `<modules>` 声明的总体方向：`huoling-admin → huoling-modules/* → huoling-framework → huoling-common`。业务模块依赖链大致是 `wms ← scm ← fin ← ecom`，系统链是 `system ← monitor ← dashboard`，`workflow`、`ai` 只依赖 `framework`。写跨模块代码前先看现有接口：文档约定 Java 只能调用对方模块 Service，不能直接注入其他模块的 Mapper；跨模块只读 JOIN 在 XML 中允许。

## 4. 后端请求链路

```text
Vue 页面 (views)
  → import API (src/api/<模块>/*.js)
  → axios 实例 baseURL '/api'，自动加 Authorization: Bearer <token> 与 Accept-Language (src/utils/request.js)
  → 开发环境 Vite 代理 /api → http://localhost:8080；生产由 Nginx 转发
  → Spring Boot context-path /api
  → JwtAuthenticationFilter（JWT + 服务端会话校验）
  → @PreAuthorize("@ss.hasPerm('模块:资源:动作')")
  → *Controller  (@RestController + @RequestMapping + @RequiredArgsConstructor)
  → *Service    (通常直接是 @Service 具体类，不是接口 + Impl)
  → *Mapper (继承 BaseMapper) / mapper XML
  → MyBatis-Plus 拦截器：租户 → 数据权限 → 行级过滤 → 分页 → 防全表更新 → 创建人/searchKey 填充
  → PostgreSQL
```

### 统一返回与分页

- `huoling-common/.../result/R.java`：`R<T>` 固定为 `{ code, msg, data }`，成功 `code=200`；前端响应拦截器只在 `res.code === 200` 时直接返回 `res.data`，其他情况提示并 reject。
- `PageResult<T>` 是分页结果类型；MyBatis-Plus 分页拦截器（`MybatisPlusConfig`）单页最多 500 条。
- `BaseEntity` 提供自增 `id`、自动填充的 `createTime` / `updateTime`。`createBy` 字段由插入拦截器补当前用户；实体字段常带 `@JsonProperty(access = READ_ONLY)`，前端回传不会覆盖。

## 5. 必须知道的框架约定

### 5.1 功能权限

- 后端：`@PreAuthorize("@ss.hasPerm('scm:customer:list')")`，源码中约 1109 处 `@PreAuthorize`；权限字符串与 `sys_menu.perms` 对应。
- 前端：按钮用 `v-perm="'scm:customer:add'"`（`src/directives/perm.js`）；操作列也可用 `TableActions` 的 `perm` 条件。
- 菜单：`sys_menu.type` 为 `M` 目录、`C` 菜单、`F` 按钮；登录后前端从 `/auth/menus` 取菜单，按 `component` 字段（如 `scm/customer/index`）在 `src/views` 下动态注册路由（`src/router/index.js`）。

### 5.2 多租户（默认关闭）

- `huoling.tenant.enabled` 默认 `false`；开启后 `MybatisPlusConfig` 注册 `TenantLineInnerInterceptor`，由 `HuolingTenantLineHandler` 自动追加 `tenant_id` 条件，INSERT 自动填充。
- 业务表需有 `tenant_id`；唯一约束通常加租户列；平台共享表登记在 `TenantProperties.ignoreTables`；Flowable 的 `act_*` / `flw_*` 表被排除。
- 当前租户在 `TenantContext`；已登录请求由 `JwtAuthenticationFilter` 设置，`@Async` 由 `TenantTaskDecorator` 传递。
- **注意**：现有开发文档特别提醒不要写 `INSERT ... SELECT`、开启多租户时不要用 `TRUNCATE`、租户内唯一的缓存 key 要带租户 ID。新增租户基础数据实现 `TenantInitializer`。

### 5.3 数据权限

- `@DataPermission(table = "...", deptColumn = "dept_id", userColumn = "create_by")` 标在查询 Service 方法上，MyBatis-Plus 拦截器为对应表追加部门/本人范围条件；目前源码约 28 处。
- AOP 是 Spring AOP，同类内部方法互调不会生效；局部场景用 `DataPermissionContext.execute(rule, supplier)`。
- 只建议标注查询；写操作中的唯一性校验不要受数据权限影响。电商另有按店铺授权的行级过滤 `RowFilterInterceptor`（详见 docs/reference/development.md「数据权限」）。

### 5.4 日志与其他基础设施

- 增删改接口普遍加 `@OperLog(title = "...", type = OperType.INSERT/UPDATE/DELETE/IMPORT...)`，源码约 601 处；异步写操作日志，密码/密钥脱敏由框架处理。
- 金额、数量精度使用 `common/util/Decimals`（金额 2 位、数量/单价 4 位、HALF_UP）；前端用 `utils/number.js`。
- 业务单据状态变更用 `framework/data/StatusTransitions`，明细替换用 `DetailLines`，审批接入用 `framework/workflow/ApprovalFlow` / `ApprovalSupport` 等公共组件（详见开发文档「单据开发的公共组件」）。

## 6. 典型业务样例：客户管理

改客户相关功能时可从这条链路入手：

- 后端入口：`huoling-modules/huoling-scm/src/main/java/com/huoling/erp/modules/scm/controller/ScmCustomerController.java`
  - `@RequestMapping("/scm/customer")`，列表 `GET /scm/customer` 需要 `scm:customer:list`，新增需要 `scm:customer:add`，修改 `edit`，删除 `remove`，合并 `merge`；
  - 增删改方法配 `@Validated(Create.class/Update.class)` 与 `@OperLog`；`/options` 登录即可访问，供下拉分页搜索。
- 后端业务逻辑：同模块 `service/ScmCustomerService.java`（`@Service` + 构造器注入多个 Mapper/框架服务），实体 `entity/ScmCustomer.java`，Mapper `mapper/ScmCustomerMapper.java`，SQL 在 `huoling-scm/src/main/resources/mapper/scm/`。
- 前端页面：`huoling-web/src/views/scm/customer/index.vue`、`CustomerForm.vue`；接口集中在 `huoling-web/src/api/scm/partner.js` 和 `pricing.js`。`partner.js` 用 `type = customer | supplier` 复用 `/scm/${type}` 接口。
- 数据库表：`sql/init.sql` 约 2275 行 `CREATE TABLE scm_customer`；种子菜单在约 5832 行（`component='scm/customer/index'`、`perms='scm:customer:list'`）。

## 7. 前端与移动端结构

### Web（`huoling-web`）

- 页面 `src/views/<模块>/<页面>/index.vue`；接口 `src/api/<模块>/*.js`；通用组件 `src/components`；组合式函数 `src/composables`（`useTable`、`useColumns`、`useFormDrawer`、`useDict`、`useAction` 等）；语言包 `src/locales`。
- 路由：`src/router/index.js` 固定登录/回调/首页/个人中心等，业务路由全部动态来自 `/auth/menus`。
- 状态：Pinia，`src/store/user.js`、`app.js`、`dict.js`、`config.js`。
- 请求：`src/utils/request.js` 已统一处理 token、`Accept-Language`、`R` 解包、401 跳登录、错误提示、Blob 下载。
- 样式约定：列表页根元素 `table-page`、表格卡片 `table-card`，组合式组件和列宽规则见 `docs/reference/development.md` 的「新增一个业务模块」小节（约 1303–1333 行）。

### 移动端（`huoling-mp`）

- uni-app + Vue 3，目标包括微信小程序和安卓 App（`package.json` 脚本：`build:mp-weixin`、`build:h5`、`build:app`）。
- 本机 `node_modules` 缺 `@dcloudio/uni-app-plus`，尚未运行其构建；动移动端前先 `npm install` 并单独建立基线。

## 8. 数据库与迁移

- 构建依赖中没有 Flyway / Liquibase；没有自动迁移。
- `sql/init.sql` 是完整重建脚本：先 `DROP TABLE IF EXISTS` 再建表与插入初始数据；种子包含 `admin`、`test` 账号（默认密码见脚本首行）。
- 现有库的一次性迁移只有 `sql/20261201_remove_mobile_menu.sql`，是带校验 SQL 的手写事务脚本。后续表结构改动需要明确约定：新增一次性迁移脚本并同步更新 `init.sql`，不能依赖自动迁移。
- Flowable 的 `ACT_*` 表不在 `init.sql` 中，由引擎启动时自动创建/升级。
- 当前 dev 配置连接本机 PostgreSQL（默认 `localhost:5432/huoling_erp`，默认账号/密码见 `application-dev.yml`）与 Redis；`prod` 全部取环境变量。

## 9. 关键源码入口索引

| 主题 | 位置 |
| --- | --- |
| 模块列表 / 版本管理 | 根 `pom.xml`（`<modules>`、`dependencyManagement`） |
| 统一返回 / 基础实体 | `huoling-common/.../result/R.java`、`.../base/BaseEntity.java` |
| 安全过滤链 | `huoling-framework/.../config/SecurityConfig.java`、`.../security/JwtAuthenticationFilter.java` |
| MyBatis-Plus 拦截器 | `huoling-framework/.../config/MybatisPlusConfig.java` |
| 多租户 | `huoling-framework/.../tenant/HuolingTenantLineHandler.java`、`TenantContext.java` |
| 数据权限 | `huoling-framework/.../security/datascope/DataPermission.java`、`DataPermissionAspect.java` |
| 主配置 | `huoling-admin/src/main/resources/application.yml`；`application-dev.yml`；`application-prod.yml` |
| 前端请求与路由 | `huoling-web/src/utils/request.js`、`huoling-web/src/router/index.js`、`src/directives/perm.js` |
| 构建 / 启动 | 根 `pom.xml`（公共编译约定与插件管理）、`huoling-admin/pom.xml`（`spring-boot-maven-plugin`） |

> 现有 `docs/reference/development.md` 在权限模型、多租户、数据权限和二次开发约定上写得很细，可以作为查规范的主文档；其中关于测试与 H2 的陈述需以 [01-baseline.md](01-baseline.md) 和 [04-risks.md](04-risks.md) 的实测结论为准。
