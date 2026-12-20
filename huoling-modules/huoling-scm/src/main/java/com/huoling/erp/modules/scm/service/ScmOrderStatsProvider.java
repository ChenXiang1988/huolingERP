package com.huoling.erp.modules.scm.service;

import com.huoling.erp.framework.stats.OrderStatsProvider;
import com.huoling.erp.modules.scm.mapper.ScmOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * {@link OrderStatsProvider} 的供应链实现：复用 ScmOrderMapper 的订单聚合查询。
 * Mapper 查询会经过 MyBatis-Plus 的数据权限拦截器，调用方用 DataPermissionContext 设置的规则对 scm_order 生效。
 */
@Component
@RequiredArgsConstructor
public class ScmOrderStatsProvider implements OrderStatsProvider {

    private final ScmOrderMapper orderMapper;

    @Override
    public BigDecimal auditedOrderAmount(OrderKind kind, LocalDate begin, LocalDate end) {
        return orderMapper.selectAuditedAmount(
                kind == OrderStatsProvider.OrderKind.PURCHASE
                        ? com.huoling.erp.modules.scm.model.OrderKind.PURCHASE
                        : com.huoling.erp.modules.scm.model.OrderKind.SALES,
                begin, end);
    }

    @Override
    public long openOrderCount(OrderKind kind) {
        return orderMapper.countOpenOrders(
                kind == OrderStatsProvider.OrderKind.PURCHASE
                        ? com.huoling.erp.modules.scm.model.OrderKind.PURCHASE
                        : com.huoling.erp.modules.scm.model.OrderKind.SALES);
    }
}
