package com.huoling.erp.modules.fin.service;

import com.huoling.erp.framework.ref.RefType;
import com.huoling.erp.framework.ref.ReferenceChecker;
import com.huoling.erp.modules.fin.mapper.FinRefMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 删除主数据前检查本模块的单据是否引用
 */
@Component
@RequiredArgsConstructor
public class FinReferenceChecker implements ReferenceChecker {

    private final FinRefMapper refMapper;

    @Override
    public String findReference(RefType type, Long id) {
        return switch (type) {
            case CUSTOMER -> refMapper.findCustomer(id);
            case SUPPLIER -> refMapper.findSupplier(id);
            case USER -> refMapper.findUser(id);
            case DEPT -> refMapper.findDept(id);
            case MATERIAL_CATEGORY -> refMapper.findMaterialCategory(id);
            default -> null;
        };
    }
}
