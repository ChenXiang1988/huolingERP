package com.huoling.erp.modules.scm.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huoling.erp.common.result.PageResult;
import com.huoling.erp.framework.security.datascope.DataPermission;
import com.huoling.erp.framework.workflow.identity.FlowIdentityProvider;
import com.huoling.erp.modules.scm.dto.OrderSummaryRow;
import com.huoling.erp.modules.scm.mapper.ScmOrderStatsMapper;
import com.huoling.erp.modules.scm.model.OrderKind;
import com.huoling.erp.modules.scm.model.OrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 订单统计（只读）：已审核及以后（含执行中、已完成、已关闭）的订单明细按往来单位、业务员、物料、月份汇总，
 * 金额为按汇率折算的本位币价税合计。按订单的数据权限（制单部门 / 制单人）过滤，与订单列表一致
 */
@Service
@RequiredArgsConstructor
public class ScmOrderStatsService {

    /** 汇总维度 */
    public enum GroupBy {
        /** 往来单位：销售为客户，采购为供应商 */
        PARTNER,
        /** 业务员（销售订单） */
        SALESMAN,
        MATERIAL,
        MONTH
    }

    /**
     * 汇总条件
     *
     * @param partner  往来单位名称或编码，模糊匹配
     * @param material 物料名称或编码，模糊匹配：只统计该物料的明细
     * @param salesman 业务员姓名，模糊匹配
     */
    public record SummaryQuery(OrderKind kind, GroupBy by, LocalDate begin, LocalDate end, String partner, String material,
                               String salesman) {
    }

    private final ScmOrderStatsMapper statsMapper;
    private final FlowIdentityProvider identityProvider;

    /** 前 size 个分组（total 为分组总数） */
    @DataPermission(table = "scm_order", deptColumn = "dept_id", userColumn = "create_by")
    public PageResult<OrderSummaryRow> summary(SummaryQuery q, long size) {
        Page<OrderSummaryRow> page = Page.of(1, size);
        List<Long> salesmanIds = salesmanIds(q.salesman());
        statsMapper.selectSummary(page, q.kind(), q.by(), OrderStatus.AUDITED, q.begin(), q.end(), q.partner(), q.material(),
                q.salesman(), salesmanIds);
        if (q.by() == GroupBy.SALESMAN && !page.getRecords().isEmpty()) {
            List<Long> ids = page.getRecords().stream().map(OrderSummaryRow::getGroupId)
                    .filter(Objects::nonNull).distinct().toList();
            if (!ids.isEmpty()) {
                Map<Long, String> names = identityProvider.getUserNames(ids);
                page.getRecords().forEach(r -> r.setGroupName(r.getGroupId() == null ? null : names.get(r.getGroupId())));
            }
        }
        return PageResult.of(page);
    }

    /** 相同条件的合计：订单数、数量、金额 */
    @DataPermission(table = "scm_order", deptColumn = "dept_id", userColumn = "create_by")
    public OrderSummaryRow total(SummaryQuery q) {
        return statsMapper.selectTotal(q.kind(), OrderStatus.AUDITED, q.begin(), q.end(), q.partner(), q.material(), q.salesman(),
                salesmanIds(q.salesman()));
    }

    /** 业务员姓名（昵称包含关键字）转换为用户 ID 集合，不在 SQL 中 JOIN sys_user */
    private List<Long> salesmanIds(String salesman) {
        if (salesman == null || salesman.isBlank()) {
            return List.of();
        }
        return identityProvider.listUserIdsByNicknameKeyword(salesman);
    }
}
