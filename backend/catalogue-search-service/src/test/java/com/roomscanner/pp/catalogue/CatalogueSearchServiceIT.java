package com.roomscanner.pp.catalogue;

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
class CatalogueSearchServiceIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("test-schemas.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("CATALOGUE_DB_URL", POSTGRES::getJdbcUrl);
        registry.add("CATALOGUE_DB_USER", POSTGRES::getUsername);
        registry.add("CATALOGUE_DB_PASSWORD", POSTGRES::getPassword);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void pingAnswersWithTheGatewayTraceId() throws Exception {
        String trace = UUID.randomUUID().toString();
        mvc.perform(get("/branches/ping").header("X-Trace-Id", trace).header("X-Provider-Id", "p-1"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Trace-Id", trace))
                .andExpect(jsonPath("$.service").value("catalogue-search-service"))
                .andExpect(jsonPath("$.providerId").value("p-1"))
                .andExpect(jsonPath("$.traceId").value(trace));
    }

    @Test
    void flywayMigratedEverySchema() {
        for (String schema : new String[] {"shard_vn", "shard_sg", "global"}) {
            Integer applied = jdbc.queryForObject(
                    "SELECT count(*) FROM " + schema + ".flyway_schema_history WHERE success", Integer.class);
            assertThat(applied).as(schema).isGreaterThanOrEqualTo(1);
        }
    }

    @Test
    void errorsUseTheStandardBody() throws Exception {
        mvc.perform(get("/no-such-endpoint"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.httpStatus").value(404));
    }
}
