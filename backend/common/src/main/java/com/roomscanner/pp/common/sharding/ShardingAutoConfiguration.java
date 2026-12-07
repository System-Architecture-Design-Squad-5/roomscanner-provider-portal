package com.roomscanner.pp.common.sharding;

import com.zaxxer.hikari.HikariDataSource;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * With {@code pp.sharding.enabled=true}: one Hikari pool per schema from the normal {@code spring.datasource.*}
 * settings, a routing {@code DataSource} on top, and sharded Flyway migrations.
 *
 * <p>Spring Boot's own Flyway still starts (so JPA waits for migrations), but its migration step is replaced
 * by {@link ShardedFlywayRunner}. Put migrations in {@code db/migration/shard} and {@code db/migration/global},
 * not in {@code db/migration}.
 */
@AutoConfiguration(before = DataSourceAutoConfiguration.class)
@ConditionalOnClass({HikariDataSource.class, Flyway.class})
@ConditionalOnProperty(prefix = "pp.sharding", name = "enabled", havingValue = "true")
@EnableConfigurationProperties({ShardingProperties.class, DataSourceProperties.class})
public class ShardingAutoConfiguration {

    @Bean
    @Primary
    public ShardRoutingDataSource dataSource(DataSourceProperties dataSourceProperties, ShardingProperties sharding) {
        if (sharding.getShards().isEmpty()) {
            throw new IllegalStateException("pp.sharding.shards must list at least one schema");
        }
        Map<String, DataSource> shards = new LinkedHashMap<>();
        for (String shard : sharding.getShards()) {
            shards.put(shard, pool(dataSourceProperties, shard, sharding.getMaximumPoolSize()));
        }
        DataSource global = pool(dataSourceProperties, sharding.getGlobalSchema(), sharding.getMaximumPoolSize());
        return new ShardRoutingDataSource(shards, global);
    }

    @Bean
    public ShardedFlywayRunner shardedFlywayRunner(ShardRoutingDataSource dataSource, ShardingProperties sharding) {
        return new ShardedFlywayRunner(dataSource, sharding);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(FlywayMigrationStrategy.class)
    static class FlywayStrategy {

        /** Replaces Boot's single-schema migration with the sharded one. */
        @Bean
        FlywayMigrationStrategy shardedFlywayMigrationStrategy(ShardedFlywayRunner runner) {
            return flyway -> runner.migrate();
        }
    }

    private static HikariDataSource pool(DataSourceProperties properties, String schema, int maxPoolSize) {
        HikariDataSource ds = properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
        ds.setSchema(schema);
        ds.setPoolName("pp-" + schema);
        ds.setMaximumPoolSize(maxPoolSize);
        return ds;
    }
}
