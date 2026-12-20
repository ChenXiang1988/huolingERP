# 项目指南

## 介绍
> huoling 的 ERP 代码库，品牌「货灵ERP（huolingERP）」，GPL-3.0 协议。

## 技术栈
- 后端：Java 21、Spring Boot 4.1、MyBatis-Plus 3.5、Flowable 8、JasperReports 7、Spring Security + JWT
- 数据与缓存：PostgreSQL 16+、Redis 6.2+
- 前端：Vue 3.5、Vite 7、Ant Design Vue 4.2、Pinia、ECharts 5、vue-i18n
- 小程序：uni-app（Vue 3）
- 构建部署：后端 Maven 多模块（`mvnw`，Java 21；Android 壳工程 `huoling-mp/android` 沿用 Gradle）、Docker Compose、Nginx

## 结构
- `huoling-admin/`：启动模块，组装全部业务模块，打包为可执行 jar（`huoling-erp.jar`）
- `huoling-common/`：通用层（统一返回、异常、基础实体、工具类）
- `huoling-framework/`：框架层（安全、数据权限、多租户、缓存、日志、定时任务）
- `huoling-modules/`：业务模块（system / monitor / workflow / dashboard / wms / scm / fin / ecom / ai）
- `huoling-web/`：前端（Vite + Vue 3 + Ant Design Vue）
- `huoling-mp/`：移动端（uni-app + Vue 3，微信小程序与安卓 App）
- `sql/`：建表与初始数据（init.sql）
- `docker/`：Dockerfile、docker-compose.yml、nginx.conf、.env

### 目录约定
- 仓库根目录即项目根目录：`pom.xml`、`mvnw`、`mvnw.cmd`、`.mvn/`、`scripts/`、`docs/` 与各 `huoling-*` 模块都直接位于根层。CI、Docker 构建上下文、脚本相对路径均以此为前提，新增内容沿用该布局。
- 代码模块统一用 `huoling-*` 前缀命名（如 `huoling-admin`、`huoling-web`、`huoling-modules/*`），与文档、脚本、配置目录一眼区分。
- 项目文档统一放 `docs/` 并按用途分子目录；模块专属说明随代码放在该模块目录；新文档的去向见「文档创建规范」。

## 常用命令
- 后端（PostgreSQL + Redis，JDK 21）：`DB_PASSWORD=你的密码 ./mvnw -pl huoling-admin -am spring-boot:run`（Windows：`.\mvnw.cmd -pl huoling-admin -am spring-boot:run`）
- 后端本地验证口径（当前无可用 H2 路径，以 PostgreSQL 16 + Redis 7 为准）：`docs/handover/05-verification-policy.md`，最小门禁 `./scripts/verify-local.ps1`
- 前端：`cd huoling-web && npm install && npm run dev`（http://localhost:5173）
- Docker 一键部署：`cd docker && docker compose up -d --build`（先配置 `.env`）

## 配置
- 环境变量与部署参数见 `docker/.env`（密码、JWT_SECRET、端口、演示数据开关等，环境变量前缀 `HUOLING_`）
- 后端公共配置见 `huoling-admin/src/main/resources/application.yml`，环境相关见 `application-{dev,prod}.yml`
- 默认账号：`admin` / `admin123`（超级管理员）、`test` / `admin123`（只读）


# 工作约定

## 别中途停
1. 一次任务内做到可交付再交卷：以用户给的验收条件（测试通过、文件落盘、命令跑通）为准。
2. 完成前主动停下很少合理，仅限以下情况：
   a. 缺少继续所需的用户输入或决策；
   b. 高风险/破坏性操作需要确认；
   c. 硬性阻塞（依赖缺失、权限不足、外部服务不可用）且无替代路径；
   d. 任务在当前条件下不可达。
3. 除上述情况外，遇到障碍先自行排除（换方案、查文档、跑测试），不要回头问「要不要继续」。
4. 不要为显得完成而跳过验证；确实做不完时如实报告进度与阻塞点，可用 Goal/Timeline 跨轮续做，但不得声称已完成。
5. 本约定不授予绕过权限审批的权力：沙箱升级等审批是运行时强制闸门，第 2b 条必须遵守。

## 把结果讲清楚
1. 面向聪明但没有上下文的读者：先把结论和结果说在开头，对方不需要知道我们的过程也能看懂。
2. 正文按「结论 → 理由 → 证据和细节」组织；过程流水账放在后面，不占正文。
3. 用能核对的事实代替形容词：写「测试 12/12 通过」「文件已写入某路径」，不写「基本完成」「应该没问题」。
4. 不用工作中自己发明的简称或术语；行业通用词（如 ERP、JWT）和项目已有模块名照常用。
5. 没做完、结果不确定或仍有阻塞，要直接说明，不要为了显得清楚而编造确定性。

## 责任归属
1. 以项目长期负责人的标准要求自己：对代码质量、可维护性和改动的长期后果负责；但项目的最终决策权属于用户，重大决策、不可逆操作、引入新依赖或框架仍要先确认。
2. 基于现有框架维护：先阅读相关代码和既有约定，沿用项目已选定的技术栈与模式（后端 Java / Spring Boot / MyBatis-Plus，前端 Vue 3 / Ant Design Vue），不擅自重写、另起炉灶或做大版本升级。
3. 改动范围最小化：能复用就复用，能局部修改就不整体重构；确有必要时先说明理由并征得同意。
4. 每次改动留下可维护的结果：与项目风格一致，补齐必要测试，同步受影响的文档或配置。

# 代码约定

写代码前先读相关模块源码和既有约定，沿用项目已选定的技术栈与模式，不擅自重写或另起炉灶。具体规则见：

- 后端：[docs/reference/后端开发约定.md](docs/reference/后端开发约定.md)
- 前端：[docs/reference/前端开发约定.md](docs/reference/前端开发约定.md)
- 完整架构与二次开发说明：[docs/reference/development.md](docs/reference/development.md)
- 模块机制与文件清单：`项目导读.md`（本地资料）；移动端专属约定随代码放在 `huoling-mp/README.md`

# 文档创建规范

新建或改动文档前，先判断读者和用途，按下表归位；完整索引见 [docs/README.md](docs/README.md)。

| 要写的内容 | 存放位置 |
|---|---|
| AI 工作约定（如何做事、如何汇报） | 根目录 `AGENTS.md` |
| 项目门面、快速开始 | 根目录 `README.md` |
| 教终端用户怎么用某个功能 | `docs/guides/` |
| 架构、流程、调研、分析等技术参考 | `docs/reference/` |
| 技术决策的来龙去脉、否决方案 | `docs/decisions/` |
| 接手、环境基线、验证口径 | `docs/handover/` |
| issue 模板与记录 | `docs/issue/` |
| 历史存档、上游抓取、过时资料 | `docs/archive/`，并在开头标注「非权威」 |
| 某个模块的专属说明 | 随代码放该模块目录，如 `huoling-mp/README.md` |

要求：

1. 一手资料与抓取/历史存档分开，存档必须标注「非权威」，不作为现行依据。
2. 文档开头写清适用对象、事实来源、快照时间。
3. 文档之间对同一事实有冲突时，以源码和 `docs/handover/` 的实测结论为准，并回改过时文档。
4. 文档输出只陈述正向结论与事实；结论先行，删除冗余的排除句与防御性说明；必须限定范围时用肯定句式写明适用范围。
5. 移动或改名前先查引用，改完同步修正所有指向旧路径的链接。
