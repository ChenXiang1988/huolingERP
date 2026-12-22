package com.huoling.erp;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 财务模块收付款核销集成测试：真实 Spring 上下文 + 一次性 PostgreSQL 16 + sql/init.sql 种子数据。
 * 覆盖收款核销应收单的成功路径、核销金额超过未核销金额被拒、非现金银行科目被拒、无权限账号被拒。
 *
 * <p>使用种子客户 C001（id=1）与现金科目 1001（id=1）；测试类共享同一个数据库，
 * 因此每个用例都创建独立的应收单（手工应收），断言以自己创建的单据为准，不依赖全局余额。</p>
 */
class FinSettlementIntegrationTests extends BusinessIntegrationTestSupport {

    private static final long CUSTOMER_ID = 1L;
    private static final long CASH_ACCOUNT_ID = 1L;
    /** 非现金/银行科目：1122 应收账款（id=5），用于验证结算科目限制 */
    private static final long RECEIVABLE_ACCOUNT_ID = 5L;

    @Test
    void receiptWritesOffReceivableAndUpdatesBillAndSkillStatus() {
        String token = adminToken();
        BigDecimal billAmount = new BigDecimal("100.00");
        long billId = createReceivableBill(token, billAmount);

        Map<String, Object> payload = receiptPayload(billId, new BigDecimal("100.00"), CASH_ACCOUNT_ID, null);
        JsonNode created = post("/fin/settlement/receipt", token, payload);
        assertOk(created);
        long settlementId = created.get("data").asLong();

        JsonNode settlement = getSettlement(token, settlementId);
        assertThat(text(settlement, "status")).isEqualTo("APPROVED");
        assertThat(decimal(settlement, "amount")).isEqualByComparingTo("100.00");
        assertThat(text(settlement, "partnerName")).isNotBlank();

        JsonNode bill = findBill(token, billId);
        assertThat(text(bill, "status")).isEqualTo("SETTLED");
        assertThat(decimal(bill, "settledAmount")).isEqualByComparingTo("100.00");

        // 已生效的收付款单不能再确认（不是草稿）
        JsonNode confirmAgain = post("/fin/settlement/receipt/" + settlementId + "/confirm", token, null);
        assertThat(confirmAgain.get("code").asInt()).isNotEqualTo(200);
        assertThat(confirmAgain.get("msg").asString()).contains("不是草稿");
    }

    @Test
    void writeOffExceedingBillOutstandingAmountIsRejected() {
        String token = adminToken();
        long billId = createReceivableBill(token, new BigDecimal("50.00"));

        JsonNode response = post("/fin/settlement/receipt", token,
                receiptPayload(billId, new BigDecimal("80.00"), CASH_ACCOUNT_ID, null));

        assertThat(response.get("code").asInt()).isNotEqualTo(200);
        assertThat(response.get("msg").asString()).contains("核销金额超过未核销金额");
        assertThat(text(findBill(token, billId), "status")).isEqualTo("UNSETTLED");
    }

    @Test
    void nonCashBankAccountIsRejectedAsSettlementAccount() {
        String token = adminToken();
        long billId = createReceivableBill(token, new BigDecimal("30.00"));

        JsonNode response = post("/fin/settlement/receipt", token,
                receiptPayload(billId, new BigDecimal("30.00"), RECEIVABLE_ACCOUNT_ID, null));

        assertThat(response.get("code").asInt()).isNotEqualTo(200);
        assertThat(response.get("msg").asString()).contains("结算账户必须是库存现金或银行存款科目");
        assertThat(text(findBill(token, billId), "status")).isEqualTo("UNSETTLED");
    }

    @Test
    void readOnlyUserCannotCreateReceipt() {
        String token = readOnlyTestToken();

        JsonNode response = post("/fin/settlement/receipt", token,
                receiptPayload(1L, new BigDecimal("10.00"), CASH_ACCOUNT_ID, null));

        assertThat(response.get("code").asInt()).isEqualTo(403);
    }

    @Test
    void approvedReceiptGeneratesBalancedVoucherWithDebitCashAndCreditReceivable() {
        String token = adminToken();
        long billId = createReceivableBill(token, new BigDecimal("120.00"));

        JsonNode created = post("/fin/settlement/receipt", token,
                receiptPayload(billId, new BigDecimal("120.00"), CASH_ACCOUNT_ID, null));
        assertOk(created);
        long settlementId = created.get("data").asLong();

        // 收款单为已生效状态，为它生成凭证（重复生成应被跳过）
        JsonNode generated = post("/fin/settlement/receipt/voucher/" + settlementId, token, null);
        assertOk(generated);
        assertThat(generated.get("data").asInt()).isEqualTo(1);

        JsonNode detail = getSettlement(token, settlementId);
        assertThat(text(detail, "voucherNo")).isNotBlank();
        long voucherId = detail.get("voucherId").asLong();

        JsonNode voucher = get("/fin/voucher/" + voucherId, token);
        assertOk(voucher);
        JsonNode voucherData = voucher.get("data");
        assertThat(text(voucherData, "status")).isEqualTo("DRAFT");
        assertThat(text(voucherData, "sourceType")).isEqualTo("RECEIPT");
        // 凭证制单人、分录部门名称：由 FinDisplayNames 回填，不再 JOIN sys_user / sys_dept
        assertThat(text(voucherData, "createByName")).isEqualTo("超级管理员");
        assertThat(decimal(voucherData, "totalDebit")).isEqualByComparingTo("120.00");
        assertThat(decimal(voucherData, "totalCredit")).isEqualByComparingTo("120.00");

        BigDecimal entryDebit = BigDecimal.ZERO;
        BigDecimal entryCredit = BigDecimal.ZERO;
        boolean cashDebited = false;
        boolean receivableCredited = false;
        for (JsonNode entry : voucherData.get("entries")) {
            BigDecimal debit = decimal(entry, "debit");
            BigDecimal credit = decimal(entry, "credit");
            if (debit != null) {
                entryDebit = entryDebit.add(debit);
            }
            if (credit != null) {
                entryCredit = entryCredit.add(credit);
            }
            if (text(entry, "accountCode") != null && text(entry, "accountCode").startsWith("1001")
                    && debit != null && debit.signum() > 0) {
                cashDebited = true;
            }
            if (text(entry, "accountCode") != null && text(entry, "accountCode").startsWith("1122")
                    && credit != null && credit.signum() > 0) {
                receivableCredited = true;
            }
        }
        assertThat(entryDebit).isEqualByComparingTo("120.00");
        assertThat(entryCredit).isEqualByComparingTo("120.00");
        assertThat(cashDebited).as("现金科目应借方入账").isTrue();
        assertThat(receivableCredited).as("应收账款科目应贷方入账").isTrue();
        // 列表页同样通过 FinDisplayNames 回填显示名
        JsonNode voucherPage = get("/fin/voucher?current=1&size=20", token);
        assertOk(voucherPage);
        boolean listed = false;
        for (JsonNode row : voucherPage.get("data").get("records")) {
            if (row.get("id").asLong() == voucherId) {
                assertThat(text(row, "createByName")).isEqualTo("超级管理员");
                listed = true;
            }
        }
        assertThat(listed).as("凭证列表应包含刚生成的凭证").isTrue();
        JsonNode settlementPage = get("/fin/settlement/receipt?current=1&size=20", token);
        assertOk(settlementPage);
        boolean settlementListed = false;
        for (JsonNode row : settlementPage.get("data").get("records")) {
            if (row.get("id").asLong() == settlementId) {
                assertThat(text(row, "createByName")).isEqualTo("超级管理员");
                settlementListed = true;
            }
        }
        assertThat(settlementListed).as("收款单列表应包含本次收款单").isTrue();

        JsonNode again = post("/fin/settlement/receipt/voucher/" + settlementId, token, null);
        assertOk(again);
        assertThat(again.get("data").asInt()).isZero();
    }

    private long createReceivableBill(String token, BigDecimal amount) {
        Map<String, Object> payload = Map.of(
                "kind", "AR",
                "partnerId", CUSTOMER_ID,
                "billDate", LocalDate.now().toString(),
                "amount", amount);
        JsonNode response = post("/fin/bill/ar", token, payload);
        assertOk(response);
        return response.get("data").asLong();
    }

    private Map<String, Object> receiptPayload(long billId, BigDecimal amount, long accountId, Boolean confirm) {
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("kind", "RECEIPT");
        payload.put("partnerId", CUSTOMER_ID);
        payload.put("settleDate", LocalDate.now().toString());
        payload.put("accountId", accountId);
        payload.put("method", "CASH");
        payload.put("items", List.of(Map.of("billId", billId, "amount", amount)));
        if (confirm != null) {
            payload.put("confirm", confirm);
        }
        return payload;
    }

    private JsonNode getSettlement(String token, long id) {
        JsonNode response = get("/fin/settlement/receipt/" + id, token);
        assertOk(response);
        return response.get("data");
    }

    private JsonNode findBill(String token, long billId) {
        JsonNode response = get("/fin/bill/ar?current=1&size=500&partnerId=" + CUSTOMER_ID, token);
        assertOk(response);
        for (JsonNode record : response.get("data").get("records")) {
            if (record.get("id").asLong() == billId) {
                return record;
            }
        }
        throw new AssertionError("bill " + billId + " not found in /fin/bill/ar page");
    }
}
