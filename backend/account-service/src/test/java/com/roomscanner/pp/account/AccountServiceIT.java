package com.roomscanner.pp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The service starts against a real PostgreSQL, runs its Flyway migrations and answers its ping. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class AccountServiceIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("ACCOUNT_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("ACCOUNT_DB_USER", POSTGRES::getUsername);
        registry.add("ACCOUNT_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void pingAnswersWithTheGatewayTraceId() throws Exception {
        String trace = UUID.randomUUID().toString();
        mvc.perform(get("/accounts/ping").header("X-Trace-Id", trace).header("X-Provider-Id", "p-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Trace-Id", trace))
                .andExpect(jsonPath("$.service").value("account-service"))
                .andExpect(jsonPath("$.providerId").value("p-1"))
                .andExpect(jsonPath("$.traceId").value(trace));
    }

    @Test
    void flywayMigratedEverySchema() {
        for (String schema : new String[] {"shard_0", "shard_1", "global"}) {
            Integer applied = jdbc.queryForObject(
                    "SELECT count(*) FROM " + schema + ".flyway_schema_history WHERE success", Integer.class);
            assertThat(applied).as(schema).isGreaterThanOrEqualTo(1);
        }
    }

    @Test
    void registrationTablesAreInTheirOwnedSchemas() {
        assertThat(jdbc.queryForList("""
                SELECT table_schema || '.' || table_name
                  FROM information_schema.tables
                 WHERE table_name IN ('provider_account', 'provider_activation_token', 'shard_directory')
                """, String.class)).containsExactlyInAnyOrder(
                "shard_0.provider_account",
                "shard_0.provider_activation_token",
                "shard_1.provider_account",
                "shard_1.provider_activation_token",
                "global.shard_directory");
    }

    @Test
    void errorsUseTheStandardBody() throws Exception {
        mvc.perform(get("/no-such-endpoint"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.httpStatus").value(404));
    }
}
