# 发布工作流验证记录（release.yml）

> 快照时间：2026-12-22  
> 事实来源：`main` 分支 `.github/workflows/release.yml`、`.github/workflows/ci.yml`、本次 Actions run `50997745818` 的 job 日志与 GitHub Release API 结果  
> 适用对象：需要发版、修改发布流程或排查 GitHub Release / ghcr 镜像产物的维护者

## 结论

- `release.yml` 的 Maven 发布链路已真实跑通一次：Java 21 + `./mvnw -B --no-transfer-progress clean package` 构建成功，`huoling-admin/target/huoling-erp.jar` 存在；`assets` job 上传了 5 个非空资产；`images` job 的后端/前端镜像（linux/amd64、linux/arm64）构建并推送成功。
- 2026-12-22 起预发布标签不再覆盖 `latest`：镜像 tags 去掉了强制 `type=raw,value=latest`，改由 `docker/metadata-action@v6` 默认 `flavor.latest=auto` 决定（正式语义化版本仍生成 `latest`，`v0.0.0-test` 这类预发布只生成自身版本标签）。改动在 PR #17（merge commit `6d4df09`）。
- 本次测试使用 `v0.0.0-test`（预发布），验证完成后已删除该 Release 与标签；仓库当前没有残留测试 Release/tag。

## 静态核对

| 项目 | 核对结果 |
| --- | --- |
| JDK / Maven | `release.yml` 的 `assets` job 使用 `actions/setup-java@v5`（Temurin 21），执行 `./mvnw -B --no-transfer-progress clean package`；`huoling-admin/pom.xml` 的 `<finalName>huoling-erp</finalName>` 输出 `huoling-admin/target/huoling-erp.jar` |
| 后端镜像 | `docker/backend.Dockerfile` 使用 `./mvnw ... -DskipTests clean package` 构建，最终从 `/src/huoling-admin/target/huoling-erp.jar` 复制到 `/app/huoling-erp.jar`，与迁移后的路径一致 |
| 前端镜像 | `docker/web.Dockerfile` 在 `huoling-web` 执行 `npm ci`、`npm run build`，产物在 `/web/dist`；`dist/` 打包步骤使用 `huoling-web/dist` |
| 镜像命名 | `docker/metadata-action@v6` 生成 `ghcr.io/<repository_owner>/huoling-erp-backend` 与 `ghcr.io/<repository_owner>/huoling-erp-web`；Docker 包通过 sed 把 `IMAGE_PREFIX` 设为 `ghcr.io/<owner 小写>/huoling-erp`、`IMAGE_TAG` 设为 `<version>`，compose 中的 `${IMAGE_PREFIX}-backend:${IMAGE_TAG}` / `-web:${IMAGE_TAG}` 与推送镜像名一致 |
| Docker 部署包 | sed 删除 `docker-compose.yml` 中各服务的 `build:` 块，保留 `image:`；`.env.example` 的 `IMAGE_PREFIX`/`IMAGE_TAG` 被改写为 ghcr 前缀与本次版本；`sql/init.sql` 一并打入 |
| 资产上传 | `dist/` 下生成 `huoling-erp-<version>.jar`、`huoling-web-<version>.zip`、`huoling-erp-docker-<version>.zip`、`init.sql`、`SHA256SUMS.txt`，由 `gh release upload "$TAG" dist/* --clobber` 上传；job 具有 `contents: write` 权限 |

## 本地等价演练（2026-12-22）

在 Windows 本机（JDK 21 + Node 24.15.0 / npm 11.12.1）按 `release.yml` 的步骤等价执行；当时分支为 `ci/release-prerelease-guard`（`main` 基线 `5755b32` + PR #17 改动，commit `ca1fe14`）：

- `mvnw.cmd -B --no-transfer-progress clean package`：退出码 0，BUILD SUCCESS，`huoling-admin/target/huoling-erp.jar` 生成，大小 95,340,246 字节；当次测试 14/14 通过（ecom 批次合并前的 main）。
- `huoling-web`：`npm ci` 与 `npm run build` 均退出码 0，`dist` 构建成功（耗时约 1 分 27 秒）。
- 打包等价步骤：
  - 复制 `huoling-admin/target/huoling-erp.jar` 为 `dist/huoling-erp-0.0.0-test.jar`；复制 `sql/init.sql` 到 `dist/` 与 Docker 包的 `sql/`；
  - 用与 workflow 相同的 Git Bash `sed` 命令生成 `pkg/huoling-erp-docker-0.0.0-test/docker/docker-compose.yml` 与 `.env.example`，输出中不含服务级 `build:` 键，`IMAGE_PREFIX=ghcr.io/chenxiang1988/huoling-erp`、`IMAGE_TAG=0.0.0-test`；
  - 使用 Python `zipfile` 生成 `huoling-web-0.0.0-test.zip`（1188 个文件）与 `huoling-erp-docker-0.0.0-test.zip`（3 个文件：compose、`.env.example`、`sql/init.sql`）——本机 Git Bash 没有 `zip`，压缩工具等价替代；
  - 在 `dist/` 用 Git Bash `sha256sum * > SHA256SUMS.txt`，得到 4 行摘要，逐项重算全部匹配。
- 本地产物大小：`huoling-erp-0.0.0-test.jar` 95,340,246 字节、`huoling-web-0.0.0-test.zip` 3,172,156 字节、`huoling-erp-docker-0.0.0-test.zip` 158,603 字节、`init.sql` 860,348 字节、`SHA256SUMS.txt` 361 字节（Windows 工作区为 CRLF，文本类文件与 Linux 构建产物的大小略有差异）。

## 真实触发结果（GitHub Actions）

- 触发方式：在 `main` 当前提交 `6d4df0909468284bc9b3b48079565b79da8cfc5c` 打标签 `v0.0.0-test`，创建预发布 Release（`prerelease=true`，发布时间 2026-12-22T07:12:17Z），由 `release: published` 事件触发。
- Workflow run：`50997745818`（https://github.com/ChenXiang1988/huolingERP/actions/runs/50997745818），最终状态 `completed / success`，三个 job 全部 `success`：
  - `images` 后端：`构建并推送镜像 (backend, docker/backend.Dockerfile, 货灵ERP 后端)` — success；
  - `images` 前端：`构建并推送镜像 (web, docker/web.Dockerfile, 货灵ERP 前端（Nginx）)` — success；
  - `assets`：`上传发布文件` — success。
- `assets` job 日志证据：`mvnw` 输出 `Building jar: .../huoling-admin/target/huoling-erp.jar`、`BUILD SUCCESS`，测试 `Tests run: 16, Failures: 0, Errors: 0, Skipped: 0`（发布时 main 已包含 Issue #5 的 ecom 批次）；`ls -lh dist` 显示 jar 91M、docker zip 154K、web zip 3.1M、init.sql 827K、SHA256SUMS.txt 361 字节。
- `images` job 的 `docker/metadata-action@v6` 输出（日志原文）：
  - 后端：`tags: ghcr.io/chenxiang1988/huoling-erp-backend:0.0.0-test`（无 `:latest` 标签行）；
  - 前端：`tags: ghcr.io/chenxiang1988/huoling-erp-web:0.0.0-test`（无 `:latest` 标签行）。
- 该 run 上传的 Release 资产（GitHub API 实测，`uploaded`，摘要由 GitHub 计算）：

| 资产 | 大小（字节） | sha256 |
| --- | ---: | --- |
| `huoling-erp-0.0.0-test.jar` | 95,353,685 | `f45b721622ede5b6c788df59f9266dd35fe0b6b42ca28d246cbd75e22e1e3d82` |
| `huoling-erp-docker-0.0.0-test.zip` | 157,638 | `6927bbbed124a173930596c8fa20b8ddd3df95262fc8db2bc242a5e9fe3dc287` |
| `huoling-web-0.0.0-test.zip` | 3,214,206 | `fc3d56fd35fa6f59724a492801a4374d136dbf029d4a47d9e6a5f49cf26f51e1` |
| `init.sql` | 846,798 | `fcee0a3b2fa9293f801e15790e3d5c9f0937fd03c6c07f5c7b01d153e4347dcd` |
| `SHA256SUMS.txt` | 361 | `daa2aa1756694c21e90e308b4bf4d5d5a365ad7af01f6555f370e8d82e4aa249` |

- 资产下载复核：`gh release download v0.0.0-test` 下载全部 5 个资产；`SHA256SUMS.txt` 的 4 行与被校验文件逐一匹配；`huoling-web-0.0.0-test.zip`（1189 个条目）与 `huoling-erp-docker-0.0.0-test.zip`（6 个条目，含目录）`testzip()` 均为空（完整）；jar 为有效 ZIP 归档（`PK\x03\x04`，含 `META-INF/MANIFEST.MF`）；Docker 包内 `docker-compose.yml` 无服务级 `build:` 键，`.env.example` 为 `IMAGE_PREFIX=ghcr.io/chenxiang1988/huoling-erp`、`IMAGE_TAG=0.0.0-test`。

## 清理

- 已删除测试 Release `v0.0.0-test`（id `492396128`）与 git 标签 ref；GitHub API 复查该 Release 返回 404、`GET /releases` 为空、`matching-refs/tags/v0.0.0` 为空；本地标签也已删除。
- ghcr 上本次推送的 `0.0.0-test` 镜像版本无法用当前 `gh` 凭据清理（令牌只有 `repo`/`workflow`/`read:org`/`gist`，没有 `read:packages`；`/user/packages` 返回 403）。该镜像版本只带 `0.0.0-test` 标签，`latest` 未被本次发布改写；如后续要清理测试镜像，需在 GitHub Packages 页面或使用有 `packages: write` 权限的凭据删除对应 package version。

## 维护提示

- 正式发版仍使用 `vX.Y.Z` 语义化标签：metadata-action 会生成 `X.Y.Z`、`X.Y`、`latest`；预发布（带 `-rc`/`-beta`/`-test` 等后缀）不再打 `latest`，避免测试镜像覆盖正式最新镜像。
- `release.yml` 由 GitHub Release `published` 事件或带 `tag` 输入的 `workflow_dispatch` 触发；`workflow_dispatch` 的标签必须已存在，且 `assets` job 需要该标签对应的 Release 才能 `gh release upload`。需要演练时优先使用预发布标签，结束后删除 Release 与标签。
- 本记录不改变发版前的常规门禁：提交仍需通过 `ci.yml` 的后端、前端、Docker 与模块依赖检查。
