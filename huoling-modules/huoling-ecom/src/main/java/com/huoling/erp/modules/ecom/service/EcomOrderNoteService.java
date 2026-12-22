package com.huoling.erp.modules.ecom.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huoling.erp.modules.ecom.entity.EcomOrder;
import com.huoling.erp.modules.ecom.entity.EcomOrderLog;
import com.huoling.erp.modules.ecom.entity.EcomOrderNote;
import com.huoling.erp.modules.ecom.mapper.EcomOrderMapper;
import com.huoling.erp.modules.ecom.mapper.EcomOrderNoteMapper;
import com.huoling.erp.modules.ecom.model.EcomOrderLogAction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * 订单内部备注与操作日志查询：备注每次添加一条历史（备注人、时间），订单上的备注（列表、导出显示）为最新一条（超过 255 字截断）
 */
@Service
@RequiredArgsConstructor
public class EcomOrderNoteService {

    private static final int REMARK_MAX = 255;

    private final EcomOrderNoteMapper noteMapper;
    private final EcomOrderMapper orderMapper;
    private final EcomOrderService orderService;
    private final EcomOrderLogService logService;
    private final EcomDisplayNames displayNames;

    public List<EcomOrderNote> list(Long orderId) {
        orderService.require(orderId);
        List<EcomOrderNote> rows = noteMapper.selectByOrderId(orderId);
        if (!rows.isEmpty()) {
            Map<Long, String> users = displayNames.users(rows.stream().map(EcomOrderNote::getCreateBy).toList());
            rows.forEach(r -> r.setCreateByName(users.get(r.getCreateBy())));
        }
        return rows;
    }

    /** 订单的操作日志（详情「处理记录」，新的在前，带操作人） */
    public List<EcomOrderLog> logs(Long orderId) {
        orderService.require(orderId);
        return logService.list(orderId);
    }

    @Transactional
    public Long add(Long orderId, String content) {
        orderService.require(orderId);
        String c = content.trim();
        EcomOrderNote n = new EcomOrderNote();
        n.setOrderId(orderId);
        n.setContent(c);
        noteMapper.insert(n);
        orderMapper.update(Wrappers.<EcomOrder>lambdaUpdate().set(EcomOrder::getRemark, c.length() <= REMARK_MAX ? c : c.substring(0, REMARK_MAX))
                .eq(EcomOrder::getId, orderId));
        logService.log(orderId, EcomOrderLogAction.NOTE, c);
        return n.getId();
    }
}
