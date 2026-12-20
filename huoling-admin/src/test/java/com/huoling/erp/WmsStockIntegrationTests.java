package com.huoling.erp;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 仓储模块库存集成测试：真实 Spring 上下文 + 一次性 PostgreSQL 16 + sql/init.sql 种子数据。
 * 覆盖手工入库/出库确认对库存与成本的影响、库存不足失败、非法单据类型失败、无权限账号被拒。
 */
class WmsStockIntegrationTests extends BusinessIntegrationTestSupport {

    private static final long WAREHOUSE_ID = 1L;
    private static final long LOCATION_ID = 1L;
    /** M0002 包装纸箱：未启用批次/序列号管理，适合验证数量与成本 */
    private static final long MATERIAL_ID = 2L;

    @Test
    void manualInboundAndOutboundUpdateStockQuantityAndMovingAverageCost() {
        String token = adminToken();

        BigDecimal before = currentStockQty(token);
        long inboundId = createManualInbound(token, new BigDecimal("10"), new BigDecimal("5.00"));
        JsonNode confirmInbound = post("/wms/in/" + inboundId + "/confirm", token, null);
        assertOk(confirmInbound);
        assertThat(confirmInbound.get("data").asBoolean()).isFalse();
        assertThat(currentStockQty(token)).isEqualByComparingTo(before.add(new BigDecimal("10")));
        JsonNode confirmedInbound = detail(token, "in", inboundId);
        assertThat(text(confirmedInbound, "createByName")).isEqualTo("超级管理员");
        assertThat(text(confirmedInbound, "confirmByName")).isEqualTo("超级管理员");
        // 列表页同样回填显示名（订单经 FlowIdentityProvider 批量获取，不在 SQL 中 JOIN sys_user）
        JsonNode pageResult = get("/wms/in?current=1&size=20&docNo=" + text(confirmedInbound, "docNo"), token);
        assertOk(pageResult);
        assertThat(text(pageResult.get("data").get("records").get(0), "createByName")).isEqualTo("超级管理员");
        // 库存流水中的操作人显示名同样回填
        JsonNode flowPage = get("/wms/flow?current=1&size=20&materialId=" + MATERIAL_ID, token);
        assertOk(flowPage);
        assertThat(flowPage.get("data").get("records").size()).isGreaterThan(0);
        assertThat(text(flowPage.get("data").get("records").get(0), "createByName")).isEqualTo("超级管理员");

        JsonNode afterInbound = currentStockRow(token);
        assertThat(decimal(afterInbound, "unitCost")).isEqualByComparingTo(new BigDecimal("5.00"));

        long outboundId = createManualOutbound(token, new BigDecimal("4"));
        JsonNode confirmOutbound = post("/wms/out/" + outboundId + "/confirm", token, null);
        assertOk(confirmOutbound);
        assertThat(currentStockQty(token)).isEqualByComparingTo(before.add(new BigDecimal("6")));
        assertThat(decimal(currentStockRow(token), "unitCost")).isEqualByComparingTo(new BigDecimal("5.00"));
    }

    @Test
    void outboundExceedingAvailableStockIsRejected() {
        String token = adminToken();
        BigDecimal before = currentStockQty(token);

        long outboundId = createManualOutbound(token, new BigDecimal("999999"));
        JsonNode confirm = post("/wms/out/" + outboundId + "/confirm", token, null);

        assertThat(confirm.get("code").asInt()).isNotEqualTo(200);
        assertThat(confirm.get("msg").asString()).contains("库存不足");
        assertThat(currentStockQty(token)).isEqualByComparingTo(before);

        JsonNode draft = detail(token, "out", outboundId);
        assertThat(text(draft, "status")).isEqualTo("DRAFT");
    }

    @Test
    void manualInboundRejectsBusinessOnlyType() {
        String token = adminToken();
        Map<String, Object> payload = Map.of(
                "bizType", "PURCHASE",
                "warehouseId", WAREHOUSE_ID,
                "bizDate", LocalDate.now().toString(),
                "items", List.of(Map.of("materialId", MATERIAL_ID, "locationId", LOCATION_ID, "qty", 1)));
        JsonNode response = post("/wms/in", token, payload);

        assertThat(response.get("code").asInt()).isNotEqualTo(200);
        assertThat(response.get("msg").asString()).contains("手工入库只能选择");
    }

    @Test
    void readOnlyUserCannotCreateStockDocument() {
        String token = readOnlyTestToken();
        Map<String, Object> payload = Map.of(
                "bizType", "OTHER",
                "warehouseId", WAREHOUSE_ID,
                "bizDate", LocalDate.now().toString(),
                "items", List.of(Map.of("materialId", MATERIAL_ID, "locationId", LOCATION_ID, "qty", 1)));

        JsonNode response = post("/wms/in", token, payload);

        assertThat(response.get("code").asInt()).isEqualTo(403);
    }

    private long createManualInbound(String token, BigDecimal qty, BigDecimal costPrice) {
        Map<String, Object> item = Map.of(
                "materialId", MATERIAL_ID,
                "locationId", LOCATION_ID,
                "qty", qty,
                "costPrice", costPrice);
        Map<String, Object> payload = Map.of(
                "bizType", "OTHER",
                "warehouseId", WAREHOUSE_ID,
                "bizDate", LocalDate.now().toString(),
                "remark", "集成测试-其他入库",
                "items", List.of(item));
        JsonNode response = post("/wms/in", token, payload);
        assertOk(response);
        return response.get("data").asLong();
    }

    private long createManualOutbound(String token, BigDecimal qty) {
        Map<String, Object> item = Map.of(
                "materialId", MATERIAL_ID,
                "locationId", LOCATION_ID,
                "qty", qty);
        Map<String, Object> payload = Map.of(
                "bizType", "OTHER",
                "warehouseId", WAREHOUSE_ID,
                "bizDate", LocalDate.now().toString(),
                "remark", "集成测试-其他出库",
                "items", List.of(item));
        JsonNode response = post("/wms/out", token, payload);
        assertOk(response);
        return response.get("data").asLong();
    }

    private JsonNode detail(String token, String kind, long id) {
        JsonNode response = get("/wms/" + kind + "/" + id, token);
        assertOk(response);
        return response.get("data");
    }

    private JsonNode currentStockRow(String token) {
        JsonNode response = get("/wms/stock?warehouseId=" + WAREHOUSE_ID
                + "&locationId=" + LOCATION_ID + "&materialId=" + MATERIAL_ID, token);
        assertOk(response);
        JsonNode records = response.get("data").get("records");
        assertThat(records.size()).isGreaterThan(0);
        return records.get(0);
    }

    private BigDecimal currentStockQty(String token) {
        JsonNode response = get("/wms/stock?warehouseId=" + WAREHOUSE_ID
                + "&locationId=" + LOCATION_ID + "&materialId=" + MATERIAL_ID, token);
        assertOk(response);
        JsonNode records = response.get("data").get("records");
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode record : records) {
            BigDecimal qty = decimal(record, "qty");
            if (qty != null) {
                total = total.add(qty);
            }
        }
        return total;
    }
}
