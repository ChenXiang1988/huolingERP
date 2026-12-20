package com.huoling.erp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 最小集成测试基线：真实 Spring 上下文 + PostgreSQL 16 + sql/init.sql。
 * 覆盖公共配置、管理员登录、带令牌的用户信息与菜单，以及错误密码和未登录访问的失败分支。
 */
class AuthIntegrationTests extends PostgresIntegrationTestSupport {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + "/api" + path);
    }

    private JsonNode readJson(HttpResponse<String> response) {
        return objectMapper.readTree(response.body());
    }

    private HttpResponse<String> get(String path, String bearerToken) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json")
                .GET();
        if (bearerToken != null) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> login(String username, String password) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of(
                "username", username, "password", password));
        HttpRequest request = HttpRequest.newBuilder(uri("/auth/login"))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    @Test
    void publicConfigReturnsExpectedDefaults() throws Exception {
        HttpResponse<String> response = get("/auth/config", null);
        JsonNode json = readJson(response);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.get("code").asInt()).isEqualTo(200);
        JsonNode data = json.get("data");
        assertThat(data.get("captchaMode").asString()).isEqualTo("OFF");
        assertThat(data.get("tenantEnabled").asBoolean()).isFalse();
    }

    @Test
    void adminCanLoginAndReadOwnInfoAndMenus() throws Exception {
        HttpResponse<String> loginResponse = login("admin", "admin123");
        JsonNode loginJson = readJson(loginResponse);

        assertThat(loginResponse.statusCode()).isEqualTo(200);
        assertThat(loginJson.get("code").asInt()).isEqualTo(200);
        String token = loginJson.get("data").get("token").asString();
        assertThat(token).isNotBlank();

        HttpResponse<String> infoResponse = get("/auth/info", token);
        JsonNode infoJson = readJson(infoResponse);
        assertThat(infoResponse.statusCode()).isEqualTo(200);
        assertThat(infoJson.get("code").asInt()).isEqualTo(200);
        assertThat(infoJson.get("data").get("user").get("username").asString()).isEqualTo("admin");

        HttpResponse<String> menusResponse = get("/auth/menus", token);
        JsonNode menusJson = readJson(menusResponse);
        assertThat(menusResponse.statusCode()).isEqualTo(200);
        assertThat(menusJson.get("code").asInt()).isEqualTo(200);
        JsonNode menus = menusJson.get("data");
        assertThat(menus.isArray()).isTrue();
        assertThat(menus.size()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        HttpResponse<String> response = login("admin", "not-the-right-password");
        JsonNode json = readJson(response);

        assertThat(json.get("code").asInt()).isNotEqualTo(200);
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(json.get("msg").asString()).contains("用户名或密码错误");
    }

    @Test
    void protectedEndpointRequiresToken() throws Exception {
        HttpResponse<String> response = get("/auth/info", null);
        JsonNode json = readJson(response);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(json.get("code").asInt()).isEqualTo(401);
    }
}
