package com.huoling.erp;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 集成测试公共基座：使用一次性 PostgreSQL 16 容器并导入仓库的 sql/init.sql。
 *
 * <p>容器生命周期由 JVM 关闭钩子管理，同一测试 JVM 内多个测试类共享同一个数据库；
 * 缓存使用内存实现（huoling.cache.type=memory），因此只需要 Docker 与 postgres:16 镜像，不依赖本机 PostgreSQL。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class PostgresIntegrationTestSupport {

    private static final String POSTGRES_IMAGE = "postgres:16";
    private static final String INIT_SCRIPT_IN_CONTAINER = "/docker-entrypoint-initdb.d/01-init.sql";

    private static final PostgreSQLContainer POSTGRES = startPostgres();

    private static PostgreSQLContainer startPostgres() {
        PostgreSQLContainer container = new PostgreSQLContainer(POSTGRES_IMAGE)
                .withDatabaseName("huoling_erp")
                .withUsername("huoling")
                .withPassword("huoling-test-only")
                .withStartupTimeout(java.time.Duration.ofSeconds(180));
        // Testcontainers 把 init 脚本放在 classpath 下才方便；改为直接拷贝到容器的初始化目录
        container.withCopyFileToContainer(
                org.testcontainers.utility.MountableFile.forHostPath(
                        java.nio.file.Path.of(System.getProperty("user.dir"), "..", "sql", "init.sql").toAbsolutePath().normalize()),
                INIT_SCRIPT_IN_CONTAINER);
        container.start();
        return container;
    }

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("huoling.cache.type", () -> "memory");
        registry.add("huoling.ecom.demo-data.auto-generate", () -> "false");
        registry.add("huoling.job.enabled", () -> "false");
    }
}
