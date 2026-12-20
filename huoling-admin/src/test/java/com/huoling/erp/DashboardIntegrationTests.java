package com.huoling.erp;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 首页经营数据卡片集成测试：验证 DashboardBusinessService 通过 OrderStatsProvider / BillBalanceProvider
 * （由供应链、财务模块实现）取数，种子库无订单和应收应付时各卡片仍正常返回。
 */
class DashboardIntegrationTests extends BusinessIntegrationTestSupport {

    @Test
    void businessCardsAreServedThroughProviders() {
        String token = adminToken();

        JsonNode response = get("/dashboard/business", token);
        assertOk(response);
        JsonNode cards = response.get("data");
        assertThat(cards.isArray()).isTrue();

        Map<String, JsonNode> byKey = new HashMap<>();
        for (JsonNode card : cards) {
            byKey.put(card.get("key").asString(), card);
        }
        assertThat(byKey).containsKeys("sales", "purchase", "receivable", "payable", "toShip");
        // 种子库还没有订单 / 应收应付单据：金额与数量均为 0
        assertThat(decimal(byKey.get("sales"), "value")).isEqualByComparingTo("0");
        assertThat(decimal(byKey.get("purchase"), "value")).isEqualByComparingTo("0");
        assertThat(decimal(byKey.get("receivable"), "value")).isEqualByComparingTo("0");
        assertThat(decimal(byKey.get("payable"), "value")).isEqualByComparingTo("0");
        assertThat(decimal(byKey.get("toShip"), "value")).isEqualByComparingTo("0");
    }
}
