package com.huoling.erp.framework.tenant;

/**
 * 租户显示名查询：按租户 ID 取名称，由系统模块实现（{@code SysTenantNameLookup}）。
 * 业务模块（如 AI 提示词）需要租户名称时使用，不直接查询 sys_tenant 表。
 */
public interface TenantNames {

    /** 租户 ID → 名称；不存在时返回 null */
    String nameOf(Long tenantId);
}
