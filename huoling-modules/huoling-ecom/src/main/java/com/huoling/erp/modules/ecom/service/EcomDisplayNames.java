package com.huoling.erp.modules.ecom.service;

import com.huoling.erp.framework.workflow.identity.FlowIdentityProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 电商模块列表 / 详情的显示名回填助手：用户显示名由系统模块通过 FlowIdentityProvider.getUserNames 批量提供，
 * 不在 Mapper XML 中直接 JOIN sys_user。返回可安全 get(null) 的 Map（ID 为空时返回 null 名称）。
 */
@Component
@RequiredArgsConstructor
public class EcomDisplayNames {

    private final FlowIdentityProvider identityProvider;

    /** 传入的用户 ID（可含空值）→ 显示名，不存在的用户不返回 */
    public Map<Long, String> users(Collection<Long> userIds) {
        Map<Long, String> result = new HashMap<>();
        if (userIds == null) {
            return result;
        }
        List<Long> ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            Map<Long, String> names = identityProvider.getUserNames(ids);
            if (names != null) {
                result.putAll(names);
            }
        }
        return result;
    }

    /** 单个用户 ID → 显示名；ID 为空或用户不存在时返回 null */
    public String nameOf(Long userId) {
        return userId == null ? null : users(List.of(userId)).get(userId);
    }

    /** 昵称包含关键字的用户 ID 集合（用于把昵称 LIKE 过滤从 SQL 移到参数） */
    public List<Long> userIdsByNicknameKeyword(String keyword) {
        return keyword == null || keyword.isBlank() ? List.of() : identityProvider.listUserIdsByNicknameKeyword(keyword);
    }
}
