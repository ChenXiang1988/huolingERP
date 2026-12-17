# 工作区文档审视：用途与读者

## 结论

工作区共有 23 份项目自有文档。按读者分成三类：

1. **给 AI 用的**（2 份）：`AGENTS.md`、`docs/issue/AGENTS.md`。前者是全局工作约定，后者是 issue 模板。
2. **给人类的**（15 份）：分「项目维护者」和「业务使用者」两种读者。
3. **给 AI 和人类共用的参考**（6 份）：架构、决策、分析类材料，人用来理解系统，AI 用来定位代码。

真正多余的是 `docs/offline-manual/` 三份：它们是上游「柠檬ERP」官网的网页抓取存档，品牌和配置前缀都是旧的，不是本项目的一手资料。另有 **一处需要修正的冲突**：README.md 和 AGENTS.md 仍写 `bootTestRun`（H2 免数据库）可用，但 `docs/handover/` 实测证明这条路径在当前代码里不可用——这是文档误导，不是文档本身多余。

## 一、给 AI 用的文档（2 份）

| 文档 | 用处 | 说明 |
|---|---|---|
| `AGENTS.md` | 全局工作约定 | 项目概况、别中途停、把结果讲清楚、责任归属、代码约定。所有 AI 会话自动读取，是本轮去 CodeBuddy 化后的唯一约定来源。有用，必须保留。 |
| `docs/issue/AGENTS.md` | issue 编写模板 | 内容是「本目录存 issue，模板如下」，规定需求类和 Bug 类 issue 的标准结构。它叫 AGENTS.md 是因为工具约定「每个目录放 AGENTS.md 说明用途」，本身不是 AI 行为约定。有用，但放在 AI 约定体系里是命名误用——更合适的名字是 `docs/issue/README.md` 或 `TEMPLATE.md`。 |

## 二、给人类看的文档（15 份）

### 给项目维护者 / 开发者

| 文档 | 用处 |
|---|---|
| `README.md` | 项目门面：简介、主要能力、技术栈、快速开始、Docker 部署。给第一次接触项目的人。 |
| `docs/development.md` | 最详细的开发文档（1333 行）：功能、架构、各模块设计、开发约定。维护者的主要参考。部分内容已过时（见风险）。 |
| `huoling-mp/README.md` | 移动端开发说明：功能取舍、构建命令、环境配置、语音输入接入。给做小程序的人。 |
| `docs/shipping-flowcharts.md` | 发货全链路流程图（基于实际代码绘制）。帮维护者理解发货逻辑。 |
| `docs/用户上手流程图.md` | 用户从登录到日常运营的流程图（代码版，附代码锚点）。既是业务说明，也是代码导航。 |
| `docs/代码冗余分析与优化方案.md` | 静态分析报告：主数据统一现状、副本字段、跨模块读取、机械重复行。给做架构优化的人。 |
| `CLI配置说明.md` | 本机 GitHub CLI（gh）的配置记录，注明不纳入版本管理。给本机上的 AI/人协作使用，纯本地资料。 |

### 给业务使用者

| 文档 | 用处 |
|---|---|
| `docs/仓库管理使用说明书.md` | 面向仓库管理员、采购销售、财务、运营：WMS 每个功能怎么用、单据上游是谁。 |
| `docs/offline-manual/用户手册.md` | 上游「柠檬ERP」官网用户手册的抓取存档（17713 行），品牌和配置前缀是旧的。供离线查阅，非一手资料。 |

## 三、给人和 AI 共用的参考（6 份）

| 文档 | 用处 |
|---|---|
| `docs/handover/README.md` | 接手索引：本地工具是否齐全、验证口径、阅读顺序、当前验证缺口。给人快速上手，也给 AI 定位。 |
| `docs/handover/01-baseline.md` | 本机环境基线与实测结果（JDK、Node、Gradle、Docker、数据库镜像）。 |
| `docs/handover/02-architecture.md` | 模块地图：仓库规模、各模块职责与代码量、依赖方向。 |
| `docs/handover/03-change-playbook.md` | 改动操作手册：按改动类型列出要碰哪些文件、最小验证闭环。AI 改代码时可直接查。 |
| `docs/handover/04-risks.md` | 已知风险与文档差异：H2 不可用、无测试源码、init.sql 破坏性、小程序依赖不全。 |
| `docs/handover/05-verification-policy.md` | 已确定的验证口径：以 PostgreSQL 16 + Redis 7 为准，最小门禁是 `scripts/verify-local.ps1`。 |

另外两份决策/调研材料，归在「共用参考」但读者更窄：

| 文档 | 用处 |
|---|---|
| `docs/仓库作业体系改造决策记录.md` | WMS 作业体系改造的决策记录：已确认结论、否决方案、未决问题。给参与该改造的人和 AI。 |
| `docs/西之月OMP-WMS-TMS功能描述.md` | 对「西之月供应链管理平台」的竞品/参考系统调研报告（942 行）。给做 WMS 改造决策的人参考。 |

## 四、每份文档都有用处吗

大部分有，但有三类问题：

### 1. 重复源：offline-manual 三份

`docs/offline-manual/` 下的 `部署文档.md`、`开发文档.md`、`用户手册.md` 是同一来源的网页转写——上游「柠檬ERP」官网。三份文件开头都写明：

- 内容来自 VitePress 渲染后的网页转写，非原始 Markdown；
- Mermaid 图示无法还原；
- 品牌和配置前缀是旧的（`lemon.*` / `LEMON_*`），本项目是 `huoling.*` / `HUOLING_*`。

它们是历史抓取存档，不是本项目的一手资料。项目已有 `docs/development.md`（一手开发文档）和 `README.md`（一手部署说明），三份离线抓取文档的信息价值正在被替代。建议：保留作离线查阅可以，但不要作为权威来源；如果追求精简，这是最值得清理的一组。

### 2. 过时冲突：H2 验证路径

`README.md` 和 `AGENTS.md` 都写 `./gradlew bootTestRun`（H2 内存库 + 内存缓存）是后端启动方式。`docs/handover/01-baseline.md` 和 `04-risks.md` 实测证明：当前代码没有 H2 配置、没有测试源码、没有 schema，这条路径失败；`05-verification-policy.md` 已决定改用 PostgreSQL 16 + Redis 7 验证。

这不是文档多余，而是文档之间互相矛盾。建议：把 README.md 和 AGENTS.md 里的 `bootTestRun` 描述改为指向 handover 的验证口径，避免人/AI 按错误命令操作。

### 3. 命名误用：docs/issue/AGENTS.md

它是 issue 模板，不是 AI 工作约定。虽然工具会读取它，但放在 AGENTS.md 名下容易和全局约定混淆。建议：改名为 `docs/issue/README.md` 或 `TEMPLATE.md`。注意改名后需确认工具仍按预期读取——如果工具靠文件名识别，则保留 AGENTS.md 但在开头写清「本文件是 issue 模板，不是 AI 约定」。

## 五、建议

1. **保留**：`AGENTS.md`、README.md、`docs/development.md`、`huoling-mp/README.md`、handover 全部 6 份、两份流程图、WMS 使用说明书、决策记录、竞品调研、冗余分析。它们各有明确用途。
2. **按需处理**：`docs/offline-manual/` 三份——确认无人依赖后删除，或明确标注「历史抓取存档，非权威」。
3. **修正冲突**：README.md 和 AGENTS.md 的 `bootTestRun` 描述改为指向 `docs/handover/05-verification-policy.md`。
4. **可选改名**：`docs/issue/AGENTS.md` → `docs/issue/README.md`（前提是不破坏工具读取）。
5. **本地资料**：`CLI配置说明.md`、`项目导读.md` 保持忽略，不进版本库。
6. **本次新增**：`work-ownership-analysis.md` 和本文件 `docs-ownership-audit.md` 是本次梳理的过程产物。前者已过时，可删除；本文件可作为交付物保留或删除，由你决定。
