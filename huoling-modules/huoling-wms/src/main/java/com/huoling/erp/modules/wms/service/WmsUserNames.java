package com.huoling.erp.modules.wms.service;

import com.huoling.erp.framework.workflow.identity.FlowIdentityProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 仓储模块批量获取用户显示名（昵称，没有昵称时为用户名），由系统模块通过 {@link FlowIdentityProvider#getUserNames} 提供，
 * 不在 Mapper XML 中直接 JOIN sys_user 表。
 */
@Component
@RequiredArgsConstructor
public class WmsUserNames {

    private final FlowIdentityProvider identityProvider;

    /** 传入的用户 ID 集合（可含空值）→ 用户 ID 到显示名的映射；空集合返回空 Map，不存在的用户不返回 */
    public Map<Long, String> of(Collection<Long> userIds) {
        if (userIds == null) {
            return Map.of();
        }
        List<Long> ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return identityProvider.getUserNames(ids);
    }

    /** 按 ID 取显示名，ID 为空或用户不存在时返回 null */
    public String nameOf(Map<Long, String> names, Long userId) {
        return userId == null ? null : names.get(userId);
    }
}
