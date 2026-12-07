package com.roomscanner.pp.common.sharding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** A VN write lands only in {@code shard_vn}; Flyway migrated every schema; no shard = global. */
@Testcontainers
class ShardingIT {

    @Container
    @SuppressWarnings("resource") // the with...() call returns the same container; @Testcontainers stops it
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withInitScript("db/sharding-test/init.sql");

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ShardingAutoConfiguration.class,
                        DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class,
                        JdbcTemplateAutoConfiguration.class))
                .withPropertyValues(
                        "spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "spring.datasource.username=" + POSTGRES.getUsername(),
                        "spring.datasource.password=" + POSTGRES.getPassword(),
                        "pp.sharding.enabled=true",
                        "pp.sharding.shards=shard_vn,shard_sg",
                        "pp.sharding.shard-location=classpath:db/sharding-test/shard",
                        "pp.sharding.global-location=classpath:db/sharding-test/global");
    }

    @Test
    void routesWritesToTheShardAndMigratesEverySchema() {
        runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);

            ShardContext.run("shard_vn", () -> jdbc.update("INSERT INTO item(name) VALUES ('Riverside Homestay')"));

            assertThat(count(jdbc, "shard_vn.item")).isEqualTo(1);
            assertThat(count(jdbc, "shard_sg.item")).isZero();
            assertThat(ShardContext.call("shard_sg", () -> jdbc.queryForObject("SELECT current_schema()", String.class)))
                    .isEqualTo("shard_sg");
            assertThat(jdbc.queryForObject("SELECT current_schema()", String.class)).isEqualTo("global");
            assertThat(jdbc.queryForObject("SELECT shard FROM country_shard WHERE country = 'VN'", String.class))
                    .isEqualTo("shard_vn");
            assertThat(count(jdbc, "shard_sg.flyway_schema_history")).isEqualTo(1);
            assertThat(count(jdbc, "global.flyway_schema_history")).isEqualTo(1);
        });
    }

    @Test
    void unknownShardFails() {
        runner().run(ctx -> {
            JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);
            assertThatThrownBy(() -> ShardContext.run("shard_xx", () -> jdbc.queryForObject("SELECT 1", Integer.class)))
                    .hasStackTraceContaining("shard_xx");
        });
    }

    private static int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
