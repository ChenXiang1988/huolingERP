# huoling-mp 移动端

货灵ERP 的移动端（uni-app + Vue 3），一套代码构建微信小程序与安卓 App，面向随时随地、操作轻的场景：审批、消息、工作台、仓库扫码作业、商品速查、快速开单。后端接口与 Web 端共用，权限、数据权限、多租户都由后端控制。

## 功能取舍

| 放进小程序 | 留在电脑端 |
| --- | --- |
| 审批：待办 / 已办 / 我发起的 / 抄送我的，同意、拒绝、转交、撤回；发起申请（流程中心设计的表单）；审批提醒（微信订阅消息） | 系统配置：菜单、角色、字典、参数、租户、打印模板、编码规则、第三方集成 |
| 工作台（待办汇总、经营概览）、站内消息、通知公告（列表与详情，打开即已读） | 流程设计器、表单设计、经营报表 |
| 销售：快速开单（销售出库直接开单：扫码选商品、辅助单位、明细仓库、默认价与价格参考、整单优惠 / 抹零）；商品速查（名称 / 规格 / 简拼搜索，库存与按个人设置显示的一种价格，价格按权限由后端过滤；点击看图片、库存分布、售价 / 进价历史，长按更多）；单据草稿（销售出库、采购入库草稿的审核记账、删除）；保存并审核后打印 / 分享 PDF（多份打印格式时先选择格式，后端生成 PDF，用其他应用打开打印或转发） | 字段多、明细行多的单据录入：采购 / 销售订单（需审批，手机录入列为后续计划；订单入库可用扫码收货）、凭证、成本核算、结账 |
| 仓储：库存查询（均价、库存金额）与经营历史、扫码收货、快速入库（采购入库直接开单：扫码选商品、辅助单位、默认进价、批次与有效期、序列号、库位推荐）、上架、盘点（盘盈成本价） | Excel 导入导出、供应商门户、套打与打印模板设计 |

首页待办、消息中的链接按 `src/config/entries` 中登记的 Web 端路由前缀转到小程序页面，没有对应页面的提示「请在电脑端处理」。

## 开发

```bash
cd huoling-mp && npm install
npm run dev:mp-weixin      # 编译到 dist/dev/mp-weixin，用微信开发者工具导入该目录
npm run build:mp-weixin    # 发布包 dist/build/mp-weixin
npm run dev:h5             # 浏览器调试（没有微信登录，直接用账号密码登录）
npm run i18n:check         # 多语言检查
```

- 接口地址：复制 `.env.example` 为 `.env`，设置 `VITE_API_BASE`（含 `/api`）。正式版必须是在微信公众平台「开发管理 - 服务器域名」中配置的 HTTPS 域名；开发时可在开发者工具中勾选「不校验合法域名」。H5 调试时设为 `/api`，开发服务器代理到 `VITE_PROXY_TARGET`（默认 `http://localhost:8080`，写在 `.env` 或命令行中都可以，命令行优先）。
- AppID：填写 `src/manifest.json` 的 `mp-weixin.appid`；后端设置同一个小程序的 `HUOLING_MINIAPP_APP_ID` / `HUOLING_MINIAPP_APP_SECRET`（`huoling.miniapp.*`）。

## 语音输入（商品速查）

小程序没有内置的语音识别接口。商品速查默认使用输入法自带的语音输入（微信键盘、系统输入法的麦克风），不需要任何配置。

需要「按住说话」按钮时接入微信官方的「同声传译」插件：

1. 在微信公众平台「设置 - 第三方设置 - 插件管理」中添加插件「微信同声传译」（AppID `wx069ba97219f66d99`）；
2. 在 `src/pages.json` 的 `pkg-wms` 分包中声明：`"plugins": { "WechatSI": { "version": "0.3.6", "provider": "wx069ba97219f66d99" } }`；
3. 重新编译，搜索框旁出现「按住说话」（`pkg-wms/lookup/voice.js` 检测到插件才显示）。

插件没有在后台添加就声明会导致小程序无法编译和预览，所以仓库中默认不声明。

## 登录

`wx.login` 的 code 交给后端 `POST /auth/miniapp/login` 换取 openid（openid 不返回前端）：

1. 已绑定一个账号：直接登录；
2. 同一个微信绑定了多个租户的账号（SaaS 模式）：选择租户（`/auth/miniapp/choose`）；
3. 未绑定：输入账号密码（SaaS 模式还要填租户），校验与 Web 端登录相同（验证码、失败锁定、登录日志），成功后绑定当前微信（`/auth/miniapp/bind`）。

**审批提醒**：后端配置订阅消息模板后（见 docs/reference/development.md「小程序」），小程序启动时读取模板 ID（`/auth/miniapp/config`），在用户点击时申请授权（`utils/subscribe.js` 的 `requestSubscribe`，微信要求在点击事件中同步调用）：微信登录按钮、工作台待办、审批的提交、发起申请、「我的 - 审批提醒」。每次授权可推送一条，用户勾选「总是保持」后不再弹窗。

「使用其他账号登录」（`switchAccount`）不自动登录，用于绑定另一个账号；「我的 - 解除微信绑定」删除绑定。门户账号、停用账号不能登录。密码由管理员设置或已过期时，登录后先进入修改密码页。

## 约定

- 目录：`pages` 是主包（底部导航四个页面、登录、修改密码），功能区的页面放在分包 `pkg-approval`、`pkg-notice`、`pkg-wms`（分包内可以有只给本区用的组件和工具函数，如 `pkg-wms/print.js`）；接口、语言包、工作台入口按功能区分文件，但统一放在 `src` 下：`src/api/<区>.js`、`src/locales/<语言>/<区>.js`、`src/config/entries/<区>.js`。
- 新功能入口在 `src/config/entries/<区>.js` 登记：`perm`（任一权限，空为登录即可）、`permAll`（还必须同时具备的权限）、`links`（对应的 Web 端路由前缀）、`rule`（布尔型业务参数，关闭时隐藏入口，如快速开单的 `scm.directDoc.enabled`）。业务参数用 `store/bizRules.js` 读取，只能读后端声明为前端可读的参数（`BizRuleProvider.publicKeys`）。
- 通用组件 `components/l-*`（easycom 自动引入）：`l-card`、`l-cell`、`l-field`、`l-tag`、`l-empty`、`l-load-more`、`l-segmented`、`l-scan-input`；组合函数 `usePaged`（下拉刷新 + 触底加载）、`runAction`（确认 → 调接口 → 提示 → 回调）、`useTitle`（按语言设置标题）、`scanCode` / `vibrate`。
- 多语言：小程序不能运行 vue-i18n 的消息编译，用 `src/locales/index.js` 中的最小实现（`t('a.b', { n })`）；代码中不写中文；字典英文译文、后端枚举常量与 Web 端共用（`@web/locales/en-US/dict.js`、`@web/constants/enums`）。`pages.json` 只能写中文，页面标题和底部导航运行时按语言设置。
- 小程序中没有 DOM、`window`、`localStorage`，用 `uni.*` API；平台差异用条件编译（`#ifdef MP-WEIXIN`）。

## 安卓端（离线打包）

同一套代码可编出安卓 App（`app` 平台），装到 PDA / 手机上做仓库扫码作业。当前只支持摄像头扫码；单据打印、微信登录、微信订阅消息、语音输入在 App 端不可用（打印入口不出现，登录用账号密码）。

环境：JDK 17/21、Android SDK（compileSdk 36、build-tools 36.0.0），Gradle 8.14.3 + AGP 8.12.0（HBuilderX 4.81 起的适配要求，`android/` 里已按此配好）。

**已经配好、不用每次重做：**

- 应用编号 `__UNI__F1BD439` 与包名 `com.huoling.erp`，分别写在 `src/manifest.json` 的 `appid` 和 `app-plus.distribute.android.packagename`。改包名或换签名证书都要重新申请 Appkey。
- 离线打包 Appkey 写在 `android/app/src/main/AndroidManifest.xml` 的 `dcloud_appkey`，与 appid、包名、证书 SHA-1 三者绑定，任一项不一致会提示「未配置AppKey或配置错误」。
- 正式签名证书 `huoling-release.jks` 在 `huoling-mp` 下，密码写在 `android/local.properties` 的 `storeFile` / `storePassword` / `keyAlias` / `keyPassword`，两个文件都不入库。正式包固定用它签名，换证书等于换了一个应用，不能随意替换。
- 运行时配置 `android/app/src/main/assets/data/dcloud_control.xml` 与 `assets/dcloud_control.xml` 写的是同一个 appid（运行时读 `data/` 那份，根目录那份保持同步）。
- `targetSdkVersion` 33：低于 33 时 `lintVitalRelease` 会以 `ExpiredTargetSdkVersion` 直接失败，DCloud 5.34 官方示例同为 33。

每次出包：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
npm run build:app
DCLOUD_SDK=/path/to/离线SDK bash scripts/sync-android.sh
cd android && ./gradlew assembleRelease
```

产物 `android/app/build/outputs/apk/release/app-release.apk`。`sync-android.sh` 只拷必需的 6 个 aar（SDK 里全部 123 个都拷会触发重复类），并负责把 `dist/build/app` 放进 `assets/apps/<appid>/www`、写两处 `dcloud_control.xml`。

两个容易踩的：

- **编译器与 SDK 版本要一致**。`npm run build:app` 会打印 `Compiler version`，当前项目锁在 5.26，离线 SDK 是 5.34，不一致的典型表现是启动白屏。白屏时先跑 `npx @dcloudio/uvm@latest` 把编译器升到与 SDK 对应，再重新出包。
- **`./gradlew` 首次会卡在下载**。wrapper 指向官方源，要下 100 MB 以上，网络慢时长时间无输出。可以改用本机已解压的 Gradle 直接跑 `gradle assembleRelease`，或把 `android/gradle/wrapper/gradle-wrapper.properties` 的 `distributionUrl` 换成镜像 `https://mirrors.cloud.tencent.com/gradle/gradle-8.14.3-bin.zip`。
