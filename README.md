<p align="center">
  <img src="huoling-web/public/favicon.svg" width="96" alt="货灵ERP" />
</p>

<h1 align="center">货灵ERP · Huoling ERP</h1>

<p align="center">
  <b>可私有化部署的跨境电商 ERP</b><br />
  多平台店铺、订单履约、采购仓储、业财一体，在一套系统里完成
</p>


## 简介

货灵ERP 是一套可私有化部署的跨境电商 ERP。从 11 个电商平台的店铺授权、自动拉单、打单发货，到 1688 采购、头程发货、FBA 与海外仓、广告、售后、平台结算和利润核算，跨境卖家的日常业务在一套系统里完成。平台的订单、采购、调拨都生成真实的库存流水、成本和会计凭证，利润与财务报表口径一致。

## 主要能力

- **多平台店铺**：亚马逊、速卖通、虾皮、Lazada、TikTok Shop、Temu、eBay、Shopify、沃尔玛、Ozon、美客多；授权、拉取订单、回传发货与库存、刊登改价
- **订单履约**：审单规则自动分仓选渠道、合单拆单、批量取号打单、扫描发货、物流跟踪；退货退款、售后工单、买家消息、评价管理
- **采购与仓储**：补货建议、采购计划与订单、1688 一键下单；出入库、调拨、盘点、批次与序列号、移动加权成本；移动端（微信小程序 / 安卓 PDA）扫码收货上架
- **FBA 与海外仓**：平台仓库存比对与健康度、移除订单、索赔与费用核查；谷仓、万邑通、4PX 的入库、一件代发、退件、调拨
- **业财一体**：出库生成成本与应收，结算报告回写真实费用并生成收款单核销，回款对账处理汇兑差额；总账、应收应付、凭证与财务报表
- **广告与运营**：Amazon Ads（SP / SB / SD）规则与分时调价、ASIN 监控、利润与销量分析、补货预测、产品开发
- **AI 与自动化**：AI 问数、AI 写 Listing、AI 运营日报推送钉钉 / 企业微信 / 飞书；自动化规则中心（19 种触发事件 × 12 种动作）；仿钉钉流程设计器
- **平台能力**：SaaS 多租户、菜单 / 按钮 / 数据权限、中英文界面、Docker 部署

## 技术栈

后端 Java 21 + Spring Boot 4.1 + Spring Security + MyBatis-Plus + Flowable + JasperReports，Maven 多模块（`mvnw`）；数据使用 PostgreSQL 16+ 与 Redis；前端 Vue 3.5 + Vite 7 + Ant Design Vue 4.2；移动端 uni-app（微信小程序 + 安卓 App）。

## 快速开始

需要 JDK 21 与 Node 20+。后端依赖 PostgreSQL 16 与 Redis（当前检出没有可用的 H2 免数据库路径），完整本地验证口径见 [docs/handover/05-verification-policy.md](docs/handover/05-verification-policy.md)，最小门禁是 `./scripts/verify-local.ps1`。后端用仓库自带的 Maven Wrapper 构建与启动：

```bash
./mvnw -pl huoling-admin -am spring-boot:run   # 启动后端（Windows：.\mvnw.cmd -pl huoling-admin -am spring-boot:run）
./mvnw -B clean package                        # 打包：huoling-admin/target/huoling-erp.jar
```

前端启动：

```bash
cd huoling-web && npm install && npm run dev    # 前端：http://localhost:5173
```

用初始化脚本建库后会自动生成演示数据（10 个平台店铺、40 个商品、近 120 天约 5000 张订单），默认账号 `admin` / `admin123`。注意 [sql/init.sql](sql/init.sql) 含 `DROP TABLE`，只对空库或一次性本地库执行。

Docker 一键部署：

```bash
cd docker
cp .env.example .env        # 修改密码与 JWT_SECRET
docker compose up -d --build
```

启动后访问 http://localhost（端口见 `.env` 中的 `WEB_PORT`）。

## 项目结构

```
huoling-common      通用层：统一返回、异常、基础实体、工具类
huoling-framework   框架层：安全、数据权限、多租户、缓存、日志、定时任务
huoling-modules     业务模块：system / monitor / workflow / dashboard / wms / scm / fin / ecom / ai
huoling-admin       启动模块
huoling-web         前端
huoling-mp          移动端：uni-app 微信小程序与安卓 App
sql                 建表与初始数据
docker              部署配置
```

模块依赖单向：`wms ← scm ← fin ← ecom`，`system ← monitor ← dashboard`。

## 文档

架构说明与二次开发约定见 [docs/reference/development.md](docs/reference/development.md)。

## 使用说明

本项目为作者个人练习作品，仅供作者本人学习和练习使用。不授权任何第三方使用、复制、修改或分发本项目及其任何部分。



<p align="center">© 2026 货灵ERP</p>
