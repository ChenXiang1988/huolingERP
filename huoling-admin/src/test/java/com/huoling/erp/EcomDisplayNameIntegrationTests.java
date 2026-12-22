package com.huoling.erp;

import com.huoling.erp.common.result.PageResult;
import com.huoling.erp.modules.ecom.automation.entity.EcomAutoTodo;
import com.huoling.erp.modules.ecom.automation.service.AutoTodoService;
import com.huoling.erp.modules.ecom.entity.EcomOrderLog;
import com.huoling.erp.modules.ecom.service.EcomOrderLogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 电商显示名回填集成测试：Mapper 不再 JOIN sys_user，列表 / 详情由服务层通过 FlowIdentityProvider 批量回填。
 * 验证真实 PostgreSQL 上的查询与映射：有账号的用户显示昵称，空用户与不存在的用户保持为空。
 */
class EcomDisplayNameIntegrationTests extends PostgresIntegrationTestSupport {

    private static final long ORDER_ID = 9_876_543_210L;
    private static final String TODO_TITLE = "显示名回填集成测试待办";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EcomOrderLogService orderLogService;
    @Autowired
    private AutoTodoService autoTodoService;

    private Long adminId;
    private String adminNickname;

    @BeforeEach
    void setUp() {
        adminId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username = 'admin'", Long.class);
        adminNickname = jdbcTemplate.queryForObject("SELECT nickname FROM sys_user WHERE id = ?", String.class, adminId);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM ecom_order_log WHERE order_id = ?", ORDER_ID);
        jdbcTemplate.update("DELETE FROM ecom_auto_todo WHERE title = ?", TODO_TITLE);
    }

    @Test
    void orderLogListBackfillsCreateByName() {
        jdbcTemplate.update("DELETE FROM ecom_order_log WHERE order_id = ?", ORDER_ID);
        jdbcTemplate.update("INSERT INTO ecom_order_log (order_id, action, content, create_by, create_time, update_time) "
                + "VALUES (?, 'NOTE', 'admin', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", ORDER_ID, adminId);
        jdbcTemplate.update("INSERT INTO ecom_order_log (order_id, action, content, create_by, create_time, update_time) "
                + "VALUES (?, 'NOTE', 'system', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", ORDER_ID);
        jdbcTemplate.update("INSERT INTO ecom_order_log (order_id, action, content, create_by, create_time, update_time) "
                + "VALUES (?, 'NOTE', 'missing', 999999999, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", ORDER_ID);

        List<EcomOrderLog> logs = orderLogService.list(ORDER_ID);
        Map<String, EcomOrderLog> byContent = logs.stream().collect(Collectors.toMap(EcomOrderLog::getContent, Function.identity()));

        assertThat(byContent).containsOnlyKeys("admin", "system", "missing");
        assertThat(byContent.get("admin").getCreateByName()).isEqualTo(adminNickname);
        assertThat(byContent.get("system").getCreateByName()).isNull();
        assertThat(byContent.get("missing").getCreateByName()).isNull();
    }

    @Test
    void autoTodoPageBackfillsAssigneeName() {
        jdbcTemplate.update("DELETE FROM ecom_auto_todo WHERE title = ?", TODO_TITLE);
        jdbcTemplate.update("INSERT INTO ecom_auto_todo (rule_id, assignee_id, store_id, title, status, create_time, update_time) "
                + "VALUES (1, ?, NULL, ?, 'OPEN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", adminId, TODO_TITLE);

        PageResult<EcomAutoTodo> page = autoTodoService.page(1, 20, false, null, TODO_TITLE);
        EcomAutoTodo todo = page.records().stream().filter(t -> TODO_TITLE.equals(t.getTitle())).findFirst().orElseThrow();

        assertThat(todo.getAssigneeName()).isEqualTo(adminNickname);
    }
}
