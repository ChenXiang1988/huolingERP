package com.huoling.erp.modules.fin.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 费用报销汇总的一行：按部门或费用科目汇总的报销单数、金额
 */
@Data
public class ClaimSummaryRow {

    /** 按部门汇总时的部门 ID（服务端用于回填 groupName，前端不需要） */
    private Long deptId;
    private String groupName;
    private Long claimCount;
    private BigDecimal amount;
}
