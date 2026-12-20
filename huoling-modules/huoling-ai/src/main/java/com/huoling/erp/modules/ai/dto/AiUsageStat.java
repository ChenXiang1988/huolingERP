package com.huoling.erp.modules.ai.dto;

/**
 * 用量汇总的一行
 *
 * @param key              功能（AiFeature 名称）或调用人 ID
 * @param name             调用人姓名（按功能汇总时为 null）
 * @param calls            调用次数
 * @param promptTokens     输入 token
 * @param completionTokens 输出 token
 */
public record AiUsageStat(String key, Long userId, String name, long calls, long promptTokens, long completionTokens) {

    /** 按功能汇总（没有调用人） */
    public AiUsageStat(String key, String name, long calls, long promptTokens, long completionTokens) {
        this(key, null, name, calls, promptTokens, completionTokens);
    }

    /** 返回带调用人姓名的副本（按功能汇总的行原样返回） */
    public AiUsageStat withName(String resolvedName) {
        return new AiUsageStat(key, userId, resolvedName, calls, promptTokens, completionTokens);
    }
}
