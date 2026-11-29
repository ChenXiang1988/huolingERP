package com.huoling.erp.modules.fin.service;

import com.huoling.erp.common.util.Decimals;
import com.huoling.erp.modules.fin.model.SettleKind;
import com.huoling.erp.modules.fin.model.BillKind;
import com.huoling.erp.framework.finance.PartnerBalanceProvider;
import com.huoling.erp.modules.fin.mapper.FinBillMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class FinPartnerBalanceProvider implements PartnerBalanceProvider {

    private final FinBillMapper billMapper;
    private final com.huoling.erp.modules.fin.mapper.FinAdvanceMapper advanceMapper;

    /** 应收余额 = 未核销的应收单 - 未冲抵的预收款 */
    @Override
    public BigDecimal receivableBalance(Long customerId) {
        BigDecimal v = billMapper.selectUnsettledAmount(BillKind.AR, customerId);
        BigDecimal advance = advanceMapper.sumUnused(SettleKind.RECEIPT, customerId);
        return Decimals.nz(v).subtract(Decimals.nz(advance));
    }
}
