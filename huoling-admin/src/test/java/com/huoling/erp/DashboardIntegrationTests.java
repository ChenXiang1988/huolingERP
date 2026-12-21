package com.huoling.erp;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 首页经营数据卡片集成测试：验证 DashboardBusinessService 通过 OrderStatsProvider / BillBalanceProvider
 * （由供应链、财务模块实现）取数。
 * 注意：测试类共享同一个 Testcontainers 数据库，金额随其他测试写入的数据变化，
 * 因此只断言卡片结构与数据类型，不依赖具体数值。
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
        // 五张卡片都由 Provider 正常返回数值（金额/数量），不依赖其他测试是否写入了订单或应收数据
        for (String key : new String[]{"sales", "purchase", "receivable", "payable", "toShip"}) {
            JsonNode value = byKey.get(key).get("value");
            assertThat(value).as(key + " 卡片应有数值").isNotNull();
            assertThat(value.isNumber()).as(key + " 卡片数值应为数字").isTrue();
        }
    }
}
