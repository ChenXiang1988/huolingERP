package com.huoling.erp.modules.scm.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huoling.erp.framework.ref.PartnerLookup;
import com.huoling.erp.modules.scm.entity.ScmSupplier;
import com.huoling.erp.modules.scm.mapper.ScmSupplierMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 往来单位显示名查询的供应链实现：按供应商 ID 批量查询名称，供其它模块展示使用，不暴露供应商表。
 */
@Component
@RequiredArgsConstructor
public class ScmPartnerLookup implements PartnerLookup {

    private final ScmSupplierMapper supplierMapper;

    @Override
    public Map<Long, String> supplierNames(Collection<Long> partnerIds) {
        if (partnerIds == null || partnerIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> ids = partnerIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> names = new HashMap<>();
        supplierMapper.selectList(Wrappers.<ScmSupplier>lambdaQuery()
                        .select(ScmSupplier::getId, ScmSupplier::getName)
                        .in(ScmSupplier::getId, ids))
                .forEach(s -> names.put(s.getId(), s.getName()));
        return names;
    }
}
