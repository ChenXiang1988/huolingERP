package com.huoling.erp.framework.ref;

import java.util.Collection;
import java.util.Map;

/**
 * 往来单位显示名查询：按供应商 ID 批量取名称，由供应链模块实现（{@code ScmPartnerLookup}）。
 * 业务模块（如仓库管理的库存冻结列表）展示往来单位名称时使用，不直接查询 scm_supplier 表。
 */
public interface PartnerLookup {

    /**
     * @param partnerIds 往来单位 ID 集合，可为空
     * @return 往来单位 ID → 名称；不存在或已删除的 ID 不返回
     */
    Map<Long, String> supplierNames(Collection<Long> partnerIds);
}
