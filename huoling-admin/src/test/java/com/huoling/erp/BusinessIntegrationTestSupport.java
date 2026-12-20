package com.huoling.erp;

import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * 业务集成测试的公共 HTTP 辅助：复用真实随机端口上的 Spring Boot 应用与一次性 PostgreSQL 16。
 * 登录令牌通过真实 /api/auth/login 接口获取，不绕过 Spring Security；使用 JDK HttpClient + Jackson 3 解析统一返回 R。
 */
abstract class BusinessIntegrationTestSupport extends PostgresIntegrationTestSupport {

    protected final ObjectMapper objectMapper = new ObjectMapper();

    protected final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @LocalServerPort
    protected int port;

    protected URI api(String path) {
        return URI.create("http://127.0.0.1:" + port + "/api" + path);
    }

    /** 通过真实登录接口取令牌（默认账号来自 sql/init.sql） */
    protected String loginToken(String username, String password) {
        JsonNode body = post("/auth/login", null, Map.of("username", username, "password", password));
        assertOk(body);
        String token = body.get("data").get("token").asString();
        if (token == null || token.isBlank()) {
            throw new AssertionError("login token missing for " + username);
        }
        return token;
    }

    protected String adminToken() {
        return loginToken("admin", "admin123");
    }

    protected String readOnlyTestToken() {
        return loginToken("test", "admin123");
    }

    protected JsonNode get(String path, String bearerToken) {
        return send("GET", path, bearerToken, null);
    }

    protected JsonNode post(String path, String bearerToken, Object body) {
        return send("POST", path, bearerToken, body);
    }

    protected JsonNode put(String path, String bearerToken, Object body) {
        return send("PUT", path, bearerToken, body);
    }

    private JsonNode send(String method, String path, String bearerToken, Object body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(api(path))
                    .timeout(Duration.ofSeconds(60))
                    .header("Accept", "application/json");
            if (bearerToken != null) {
                builder.header("Authorization", "Bearer " + bearerToken);
            }
            if (body != null) {
                String json = body instanceof String s ? s : objectMapper.writeValueAsString(body);
                builder.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.body() == null || response.body().isBlank()) {
                throw new AssertionError(method + " " + path + " returned empty body (HTTP " + response.statusCode() + ")");
            }
            return objectMapper.readTree(response.body());
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(method + " " + path + " failed", e);
        }
    }

    protected void assertOk(JsonNode body) {
        int code = body.path("code").asInt(-1);
        if (code != 200) {
            throw new AssertionError("expected code=200 but was " + code + ", msg=" + body.path("msg").asString());
        }
    }

    protected String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asString();
    }

    protected BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : new BigDecimal(value.asString());
    }

    protected long longValue(JsonNode node, String field) {
        return node.get(field).asLong();
    }
}
