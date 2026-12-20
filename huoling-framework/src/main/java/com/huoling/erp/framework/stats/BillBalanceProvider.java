package com.huoling.erp.framework.stats;

import java.math.BigDecimal;

/**
 * 首页经营数据的应收应付余额，由财务模块实现（{@code FinBillBalanceProvider}）。
 * 首页工作台只调用此接口，不直接查询 fin_bill 表。
 */
public interface BillBalanceProvider {

    /** 应收应付种类，取值与 fin_bill.kind 一致 */
    enum BillKind {
        AR,
        AP
    }

    /** 应收 / 应付未核销余额（全公司，不做数据权限过滤） */
    BigDecimal unsettledBalance(BillKind kind);
}
