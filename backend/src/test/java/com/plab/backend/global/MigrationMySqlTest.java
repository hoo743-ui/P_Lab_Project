package com.plab.backend.global;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * db/migration SQL을 실제 MySQL 8.4에 적용하고, 엔티티가 그 테이블과 맞는지(validate) 검사한다.
 * CI(backend 잡)에서만 돈다. 로컬에서 돌리려면 MIGRATION_TEST_DB_URL 등을 넣는다.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_DB_URL", matches = ".+")
class MigrationMySqlTest {

    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> System.getenv("MIGRATION_TEST_DB_URL"));
        r.add("spring.datasource.username", () -> System.getenv("MIGRATION_TEST_DB_USER"));
        r.add("spring.datasource.password", () -> System.getenv("MIGRATION_TEST_DB_PASSWORD"));
        r.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        r.add("spring.flyway.enabled", () -> "true");
        r.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Test
    void migrationsApplyAndMatchEntities() {
        // 컨텍스트가 뜨면 성공: Flyway 적용 + Hibernate validate 통과
    }
}
