package com.huoling.erp.modules.system.service;

import com.huoling.erp.framework.tenant.TenantNames;
import com.huoling.erp.modules.system.entity.SysTenant;
import com.huoling.erp.modules.system.mapper.SysTenantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * {@link TenantNames} 的实现：按主键读取 sys_tenant 名称（平台共享表，不按租户过滤）。
 */
@Component
@RequiredArgsConstructor
public class SysTenantNameLookup implements TenantNames {

    private final SysTenantMapper tenantMapper;

    @Override
    public String nameOf(Long tenantId) {
        if (tenantId == null) {
            return null;
        }
        SysTenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? null : tenant.getName();
    }
}
