package com.roomscanner.pp.common.sharding;

import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs Flyway once per shard schema ({@code db/migration/shard}) and once on the global schema
 * ({@code db/migration/global}). Each schema keeps its own {@code flyway_schema_history}.
 *
 * <p>The schemas already exist (created by {@code infra/postgres/init}); Flyway does not create them.
 */
public class ShardedFlywayRunner {

    private static final Logger log = LoggerFactory.getLogger(ShardedFlywayRunner.class);

    private final ShardRoutingDataSource dataSource;
    private final ShardingProperties properties;

    public ShardedFlywayRunner(ShardRoutingDataSource dataSource, ShardingProperties properties) {
        this.dataSource = dataSource;
        this.properties = properties;
    }

    public void migrate() {
        for (Map.Entry<String, DataSource> shard : dataSource.shards().entrySet()) {
            migrate(shard.getValue(), shard.getKey(), properties.getShardLocation());
        }
        migrate(dataSource.global(), properties.getGlobalSchema(), properties.getGlobalLocation());
    }

    private static void migrate(DataSource ds, String schema, String location) {
        int applied = Flyway.configure()
                .dataSource(ds)
                .schemas(schema)
                .createSchemas(false)
                .locations(location)
                .failOnMissingLocations(false)
                .load()
                .migrate()
                .migrationsExecuted;
        log.info("Flyway: {} migration(s) applied to schema {}", applied, schema);
    }
}
