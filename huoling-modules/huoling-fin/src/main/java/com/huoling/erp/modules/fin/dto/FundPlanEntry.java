package com.huoling.erp.modules.fin.dto;

import com.huoling.erp.modules.fin.model.FundDirection;
import com.huoling.erp.modules.fin.model.FundSource;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 资金计划的一笔预计收支
 *
 * @param refNo      来源单号
 * @param partnerName 往来单位 / 报销人名称（报销来源时由服务层按 userId 回填）
 * @param userId     报销单的报销人 ID（仅服务端用于回填名称，前端不需要）
 */
public record FundPlanEntry(FundDirection direction, FundSource source, Long refId, String refNo, String partnerName,
                            LocalDate dueDate, BigDecimal amount, Long userId) {

    /** 回到只读来源的名称（报销时用于回填 partnerName） */
    public FundPlanEntry withPartnerName(String resolvedName) {
        return new FundPlanEntry(direction, source, refId, refNo, resolvedName, dueDate, amount, userId);
    }
}
