package com.huoling.erp.modules.fin.service;

import com.huoling.erp.framework.org.DeptLookup;
import com.huoling.erp.framework.org.UserLookup;
import com.huoling.erp.framework.workflow.identity.FlowIdentityProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 财务模块列表 / 详情的显示名回填助手：用户显示名批量由系统模块通过 FlowIdentityProvider.getUserNames 提供，
 * 部门名称由 DeptLookup.names 提供，不在 Mapper XML 中直接 JOIN sys_user / sys_dept。
 */
@Component
@RequiredArgsConstructor
public class FinDisplayNames {

    private final FlowIdentityProvider identityProvider;
    private final DeptLookup deptLookup;
    private final UserLookup userLookup;

    /** 传入的 ID（可含空值）→ 用户显示名（昵称，没有昵称时为用户名），不存在的用户不返回 */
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

    /** 传入的部门 ID（可含空值）→ 部门名称，不存在的部门不返回 */
    public Map<Long, String> depts(Collection<Long> deptIds) {
        Map<Long, String> result = new HashMap<>();
        if (deptIds == null) {
            return result;
        }
        List<Long> ids = deptIds.stream().filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            Map<Long, String> names = deptLookup.names(ids);
            if (names != null) {
                result.putAll(names);
            }
        }
        return result;
    }

    /** 单个用户 ID → 显示名；ID 为空或用户不存在时返回 null */
    public String userName(Long userId) {
        return userId == null ? null : userLookup.nameOf(userId);
    }

    /** 昵称包含关键字的所有用户 ID（用于把「按昵称模糊搜索」的条件从 SQL 的 JOIN 移到参数里） */
    public List<Long> userIdsByNicknameKeyword(String keyword) {
        return keyword == null || keyword.isBlank() ? List.of() : identityProvider.listUserIdsByNicknameKeyword(keyword);
    }
}
