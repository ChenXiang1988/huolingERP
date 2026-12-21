package com.huoling.erp.modules.fin.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huoling.erp.common.exception.BizException;
import com.huoling.erp.framework.data.StatusTransitions;
import com.huoling.erp.common.result.PageResult;
import com.huoling.erp.modules.fin.dto.ConsumableLedgerRow;
import com.huoling.erp.modules.fin.dto.ConsumableRequest;
import com.huoling.erp.modules.fin.entity.FinConsumableUse;
import com.huoling.erp.modules.fin.entity.FinConsumableUseItem;
import com.huoling.erp.modules.fin.mapper.FinConsumableUseMapper;
import com.huoling.erp.modules.fin.model.ConsumableStatus;
import com.huoling.erp.modules.fin.model.FinConstants;
import com.huoling.erp.modules.wms.dto.StockDocItemRequest;
import com.huoling.erp.modules.wms.dto.StockDocRequest;
import com.huoling.erp.modules.wms.entity.WmsMaterial;
import com.huoling.erp.modules.wms.entity.WmsStockDoc;
import com.huoling.erp.modules.wms.model.StockBizType;
import com.huoling.erp.modules.wms.model.StockOutType;
import com.huoling.erp.modules.wms.service.DocNoService;
import com.huoling.erp.modules.wms.model.MaterialCategoryTree;
import com.huoling.erp.modules.wms.service.WmsMaterialCategoryService;
import com.huoling.erp.modules.wms.service.WmsMaterialService;
import com.huoling.erp.modules.wms.service.WmsStockDocService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 低值易耗品领用：物料分类为「低值易耗品」（存货科目 周转材料），部门领用时生成「部门领用」出库单；
 * 月末成本核算按实际单价一次摊销：借 领用单的费用科目（按领用部门），贷 周转材料
 */
@Service
@RequiredArgsConstructor
public class FinConsumableService {

    /** 领用单号的编码规则标识 */
    public static final String DOC_NO = "YH";

    private final FinConsumableUseMapper useMapper;
    private final FinAccountService accountService;
    private final WmsMaterialService materialService;
    private final WmsMaterialCategoryService categoryService;
    private final WmsStockDocService stockDocService;
    private final DocNoService docNoService;
    private final FinDisplayNames displayNames;

    public PageResult<FinConsumableUse> page(long current, long size, ConsumableStatus status, Long deptId, String keyword) {
        Page<FinConsumableUse> page = Page.of(current, size);
        useMapper.selectPageList(page, status, deptId, keyword);
        fillUseNames(page.getRecords());
        return PageResult.of(page);
    }

    public FinConsumableUse detail(Long id) {
        FinConsumableUse use = id == null ? null : useMapper.selectDetail(id);
        if (use == null) {
            throw new BizException("fin.error.requisitionNotFound");
        }
        fillUseNames(List.of(use));
        use.setItems(useMapper.selectItems(id));
        return use;
    }

    /** 部门名称、领用人显示名由系统模块批量提供，不在 SQL 中 JOIN sys_dept / sys_user */
    private void fillUseNames(List<FinConsumableUse> rows) {
        if (rows.isEmpty()) {
            return;
        }
        Map<Long, String> depts = displayNames.depts(rows.stream().map(FinConsumableUse::getDeptId).toList());
        Map<Long, String> users = displayNames.users(rows.stream().map(FinConsumableUse::getUserId).toList());
        rows.forEach(r -> {
            r.setDeptName(depts.get(r.getDeptId()));
            r.setUserName(users.get(r.getUserId()));
        });
    }

    /** 领用台账：按部门、物料汇总（参考金额） */
    public List<ConsumableLedgerRow> ledger(LocalDate begin, LocalDate end, Long deptId) {
        List<ConsumableLedgerRow> rows = useMapper.selectLedger(begin, end, deptId);
        if (!rows.isEmpty()) {
            Map<Long, String> depts = displayNames.depts(rows.stream().map(ConsumableLedgerRow::getDeptId).toList());
            rows.forEach(r -> r.setDeptName(depts.get(r.getDeptId())));
            // 原 SQL 为 ORDER BY d.name, m.code（部门名称优先），这里在回填后保持同样的排序口径
            rows.sort(java.util.Comparator
                    .comparing((ConsumableLedgerRow r) -> r.getDeptName() == null ? "" : r.getDeptName())
                    .thenComparing(r -> r.getMaterialCode() == null ? "" : r.getMaterialCode()));
        }
        return rows;
    }

    @Transactional
    public Long create(ConsumableRequest req) {
        validate(req);
        FinConsumableUse use = new FinConsumableUse();
        use.setUseNo(docNoService.next(DOC_NO));
        apply(use, req);
        use.setStatus(ConsumableStatus.DRAFT);
        useMapper.insert(use);
        saveItems(use.getId(), req);
        return use.getId();
    }

    @Transactional
    public void update(Long id, ConsumableRequest req) {
        FinConsumableUse use = requireDraft(id, "fin.error.requisitionHasIssuedCannotModified");
        validate(req);
        apply(use, req);
        useMapper.updateById(use);
        useMapper.deleteItems(id);
        saveItems(id, req);
    }

    @Transactional
    public void delete(Long id) {
        requireDraft(id, "fin.error.requisitionHasIssuedCannotDeleted");
        useMapper.deleteItems(id);
        useMapper.deleteById(id);
    }

    /** 出库：生成并确认「部门领用」出库单 */
    @Transactional
    public void confirm(Long id) {
        FinConsumableUse use = requireDraft(id, "fin.error.requisitionHasAlreadyIssued");
        List<FinConsumableUseItem> items = useMapper.selectItems(id);
        WmsStockDoc doc = stockDocService.createConfirmed(StockBizType.OUT, new StockDocRequest(StockOutType.CONSUME, use.getWarehouseId(), null,
                use.getUseDate(), "低值易耗品领用 " + use.getUseNo() // i18n-ignore
                + (StringUtils.hasText(use.getRemark()) ? "：" + use.getRemark() : ""),
                items.stream().map(i -> new StockDocItemRequest(i.getMaterialId(), i.getLocationId(), null, i.getBatchNo(), null, null,
                        i.getQty(), null, i.getRemark())).toList()), use.getUseNo());
        StatusTransitions.change(useMapper, FinConsumableUse::getId, id, FinConsumableUse::getStatus,
                ConsumableStatus.DRAFT, ConsumableStatus.CONFIRMED, w -> w.set(FinConsumableUse::getWmsDocId, doc.getId()), "fin.error.requisitionStatusHasChangedRefreshTry");
    }

    private void validate(ConsumableRequest req) {
        accountService.requireLeaves(List.of(req.expenseAccountId()));
        Map<Long, WmsMaterial> materials = materialService.getEnabled(req.items().stream().map(ConsumableRequest.Item::materialId).toList());
        MaterialCategoryTree categories = categoryService.tree();
        for (WmsMaterial m : materials.values()) {
            // 低值易耗品及其下级分类
            if (!categories.lineage(m.getCategory()).contains(FinConstants.LOW_VALUE_CATEGORY)) {
                throw new BizException("fin.error.materialNotLowValueConsumable", m.getCode(), m.getName());
            }
            if (m.isSerialManaged()) {
                throw new BizException("fin.error.materialUsesSerialNumberManagementManage", m.getCode(), m.getName());
            }
        }
    }

    private static void apply(FinConsumableUse use, ConsumableRequest req) {
        use.setDeptId(req.deptId());
        use.setUserId(req.userId());
        use.setWarehouseId(req.warehouseId());
        use.setUseDate(req.useDate());
        use.setExpenseAccountId(req.expenseAccountId());
        use.setRemark(req.remark());
    }

    private void saveItems(Long useId, ConsumableRequest req) {
        useMapper.insertItems(req.items().stream().map(r -> {
            FinConsumableUseItem item = new FinConsumableUseItem();
            item.setUseId(useId);
            item.setMaterialId(r.materialId());
            item.setLocationId(r.locationId());
            item.setBatchNo(StringUtils.hasText(r.batchNo()) ? r.batchNo().trim() : null);
            item.setQty(r.qty());
            item.setRemark(r.remark());
            return item;
        }).toList());
    }

    /** @param error 已出库时的提示（中文模板） */
    private FinConsumableUse requireDraft(Long id, String error) {
        FinConsumableUse use = id == null ? null : useMapper.selectById(id);
        if (use == null) {
            throw new BizException("fin.error.requisitionNotFound");
        }
        if (use.getStatus() != ConsumableStatus.DRAFT) {
            throw new BizException(error);
        }
        return use;
    }
}
