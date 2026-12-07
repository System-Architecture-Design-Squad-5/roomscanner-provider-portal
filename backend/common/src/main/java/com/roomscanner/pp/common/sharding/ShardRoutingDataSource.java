package com.roomscanner.pp.common.sharding;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

/**
 * Routes each connection to the pool of the schema in {@link ShardContext}; with no shard set, to the global
 * schema. An unknown shard name fails instead of silently writing to the wrong schema.
 */
public class ShardRoutingDataSource extends AbstractRoutingDataSource implements AutoCloseable {

    private final Map<String, DataSource> shards;
    private final DataSource global;

    public ShardRoutingDataSource(Map<String, DataSource> shards, DataSource global) {
        this.shards = new LinkedHashMap<>(shards);
        this.global = global;
        setTargetDataSources(new HashMap<>(this.shards));
        setDefaultTargetDataSource(global);
        setLenientFallback(false);
        afterPropertiesSet();
    }

    @Override
    protected Object determineCurrentLookupKey() {
        return ShardContext.current();
    }

    /** Shard name → pool, in configuration order. */
    public Map<String, DataSource> shards() {
        return Map.copyOf(shards);
    }

    public DataSource global() {
        return global;
    }

    @Override
    public void close() throws Exception {
        for (DataSource ds : shards.values()) {
            closeQuietly(ds);
        }
        closeQuietly(global);
    }

    private static void closeQuietly(DataSource ds) throws Exception {
        if (ds instanceof AutoCloseable closeable) {
            closeable.close();
        }
    }
}
