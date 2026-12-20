package com.huoling.erp.framework.stats;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 首页经营数据的订单统计，由供应链模块实现（{@code ScmOrderStatsProvider}）。
 * 首页工作台只调用此接口，不直接查询 scm_order 表；订单数据权限由调用方通过
 * {@code DataPermissionContext} 施加（实现类内的 Mapper 查询受当前线程的数据权限规则约束）。
 */
public interface OrderStatsProvider {

    /** 订单种类，取值与 scm_order.kind 一致 */
    enum OrderKind {
        SALES,
        PURCHASE
    }

    /** 已审核及之后（含执行中、已完成、已关闭）的订单金额（本位币），按订单日期过滤（含首尾） */
    BigDecimal auditedOrderAmount(OrderKind kind, LocalDate begin, LocalDate end);

    /** 未完成（已审核、部分完成）的订单数 */
    long openOrderCount(OrderKind kind);
}
