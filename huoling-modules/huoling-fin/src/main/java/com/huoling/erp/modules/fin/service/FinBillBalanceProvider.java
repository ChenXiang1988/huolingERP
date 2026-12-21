package com.huoling.erp.modules.fin.service;

import com.huoling.erp.framework.stats.BillBalanceProvider;
import com.huoling.erp.modules.fin.mapper.FinBillMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * {@link BillBalanceProvider} 的财务实现：复用 FinBillMapper.sumUnsettledBalance。
 */
@Component
@RequiredArgsConstructor
public class FinBillBalanceProvider implements BillBalanceProvider {

    private final FinBillMapper billMapper;

    @Override
    public BigDecimal unsettledBalance(BillKind kind) {
        return billMapper.sumUnsettledBalance(
                kind == BillBalanceProvider.BillKind.AP
                        ? com.huoling.erp.modules.fin.model.BillKind.AP
                        : com.huoling.erp.modules.fin.model.BillKind.AR);
    }
}
