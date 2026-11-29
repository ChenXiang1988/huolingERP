package com.huoling.erp.modules.fin.dto;

import com.huoling.erp.modules.fin.model.AccountDirection;
import com.huoling.erp.modules.fin.model.AccountCategory;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 科目期初余额录入行：全部启用的末级科目
 */
@Data
public class AccountOpeningRow {
    private Long accountId;
    private String code;
    private String name;
    private AccountCategory category;
    private AccountDirection direction;
    private BigDecimal debit;
    private BigDecimal credit;
}
