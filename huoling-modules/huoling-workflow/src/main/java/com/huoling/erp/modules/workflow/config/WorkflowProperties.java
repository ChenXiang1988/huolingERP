package com.huoling.erp.modules.workflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 工作流配置（huoling.workflow）
 *
 * @param databaseType 强制指定 Flowable 的数据库方言（postgresql、mysql、h2 等），为空时按 JDBC 连接自动识别。
 *                     仅当自动识别不正确（如 H2 运行在兼容模式）时才需要指定
 */
@ConfigurationProperties(prefix = "huoling.workflow")
public record WorkflowProperties(String databaseType) {
}
