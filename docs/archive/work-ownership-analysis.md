# 工作区物理子目录归属分析

## 结论

这个工作区可以分成四类：**项目源码**（人工维护、直接改）、**构建产物**（工具生成、不要直接改）、**工具私有数据**（工具自己管、通常不进版本库）、**文档与资料**（人工维护，其中带敏感或内部属性的另算）。

项目已完成去 CodeBuddy 化：CodeBuddy 专用文件与目录已删除，其通用约定已迁入 `AGENTS.md`。当前 git 状态仍有几处值得注意：`.memsearch/` 和 `AGENTS.md` 未纳入版本控制、`huoling-mp/dist/` 未被忽略。详见文末。

## 一、项目源码：人工维护，可直接修改

这些目录是产品的真正来源，改动要遵守 AGENTS.md 的约定，改完要验证。

| 目录 | 归属 |
|---|---|
| `huoling-admin/` | 后端启动模块，把各业务模块组装成一个可执行包。源码在其 `src/` 下。 |
| `huoling-common/` | 后端通用层：统一返回、异常、基础实体、工具类。 |
| `huoling-framework/` | 后端框架层：安全、数据权限、多租户、缓存、日志、定时任务等。 |
| `huoling-modules/` | 后端业务模块，按领域分：`system`、`monitor`、`workflow`、`dashboard`、`wms`、`scm`、`fin`、`ecom`、`ai`。 |
| `huoling-web/` | 前端，Vue 3 + Vite + Ant Design Vue。源码在其 `src/` 和 `public/` 下。 |
| `huoling-mp/` | 移动端，uni-app。其 `android/` 是外壳工程，`src/` 是页面与业务源码。 |
| `sql/` | 建表脚本与初始数据。 |
| `docker/` | 容器部署用的 Dockerfile、编排文件、Nginx 配置。注意 `.env` 含密码，被忽略，不进版本库。 |
| `scripts/` | 项目自带脚本。 |
| `gradle/` | 构建脚本与 Gradle 包装器。其中 `gradle/wrapper/` 是源码，`gradle/build-logic/.gradle/` 是缓存。 |
| `settings.gradle` | Gradle 多模块声明。 |

Java 模块内部有个重复规律，值得单独说明：每个模块同时存在 `src/`、`build/` 和 `bin/` 三份相同包结构。`src/` 才是源码；`build/` 和 `bin/` 都是编译 output，不要直接改。

## 二、构建产物与依赖：工具生成，不要直接改

这些目录由构建或包管理器生成，可以删除后重新生成。直接改会在下次构建时丢失。

| 目录 | 归属 |
|---|---|
| `build/`（根） | 根目录的构建输出，如检查报告。 |
| 各 Java 模块下的 `build/` | 编译后的类、打包结果、生成源码。 |
| 各 Java 模块下的 `bin/` | Eclipse/STS 的编译输出。 |
| `gradle/build-logic/.gradle/`、`huoling-web/.../.gradle/` | Gradle 本地缓存。 |
| `huoling-web/node_modules/`、`huoling-mp/node_modules/` | 前端依赖。 |
| `huoling-web/dist/`、`huoling-mp/dist/` | 前端与移动端构建产物。 |

## 三、工具私有数据：工具自己管，通常不进版本库

| 目录 | 归属 |
|---|---|
| `.git/` | Git 仓库元数据。 |
| `.gradle/`（根） | Gradle 全局缓存。 |
| `.memsearch/` | 记忆索引数据，当前未纳入版本控制。 |
| `.github/workflows/` | GitHub 自动化流程配置，属于项目源码，人工维护。 |
| `.gitignore`、`.dockerignore`、`.gitattributes` | 版本库与构建的行为配置，人工维护。 |

## 四、文档与资料

| 目录 | 归属 |
|---|---|
| `docs/` | 项目文档。其中 `offline-manual/` 被忽略；`images/uat`、`handover`、`issue` 是图片、交接材料和问题记录。 |
| `README.md` | 面向使用者的项目说明。 |
| `AGENTS.md` | 面向 AI 代理的唯一工作约定来源，含项目概况、工作约定与代码约定。当前未纳入版本控制。 |
| `项目导读.md` | 项目导读，约 590 KB，被忽略。体积很大，可能是自动生成的汇总资料。 |
| `CLI配置说明.md` | 命令行配置说明，被忽略。 |

## 当前需要留意的地方

1. `.gitignore` 有未提交的修改：清除了指向已删 CodeBuddy 文件的忽略项，并移除了相应的忽略规则行。
2. `.memsearch/` 和 `AGENTS.md` 未纳入版本控制。约定文件不进版本库，团队其他成员和后续会话就看不到。
3. AI 约定已收敛到 `AGENTS.md` 单一来源，不再多份并存。
4. 文档目录的忽略规则用了中文路径。Git 已按 UTF-8 正确匹配（`git check-ignore` 可验证），控制台显示的乱码只是终端编码问题。
5. `huoling-mp/dist/` 未被忽略（只有 `huoling-web/dist/` 被忽略）。构建产物可能被误提交，建议补上忽略规则。

## 建议

- 源码目录保持人工维护；`src/` 之外的 `build/`、`bin/`、`dist/`、`node_modules/` 一律视为可再生。
- 把 `AGENTS.md` 纳入版本控制，让团队与后续会话共享同一份约定。
- AI 约定以 `AGENTS.md` 为唯一来源，不再引入其他工具专用约定文件。
- 给 `huoling-mp/dist/` 补上忽略规则。
