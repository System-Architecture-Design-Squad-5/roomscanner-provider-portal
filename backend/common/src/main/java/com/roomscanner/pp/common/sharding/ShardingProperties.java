package com.roomscanner.pp.common.sharding;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Schema sharding inside one service database (account, catalogue, booking).
 *
 * <pre>
 * pp.sharding:
 *   enabled: true
 *   shards: [shard_vn, shard_sg]      # account-service: [shard_0, shard_1]
 * </pre>
 */
@ConfigurationProperties("pp.sharding")
public class ShardingProperties {

    private boolean enabled;

    /** Shard schema names. */
    private List<String> shards = new ArrayList<>();

    /** Schema for data that is not sharded; also the default when no shard is set. */
    private String globalSchema = "global";

    /** Flyway migrations run on every shard schema. */
    private String shardLocation = "classpath:db/migration/shard";

    /** Flyway migrations run on the global schema. */
    private String globalLocation = "classpath:db/migration/global";

    /** Pool size per schema. */
    private int maximumPoolSize = 5;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getShards() {
        return shards;
    }

    public void setShards(List<String> shards) {
        this.shards = shards;
    }

    public String getGlobalSchema() {
        return globalSchema;
    }

    public void setGlobalSchema(String globalSchema) {
        this.globalSchema = globalSchema;
    }

    public String getShardLocation() {
        return shardLocation;
    }

    public void setShardLocation(String shardLocation) {
        this.shardLocation = shardLocation;
    }

    public String getGlobalLocation() {
        return globalLocation;
    }

    public void setGlobalLocation(String globalLocation) {
        this.globalLocation = globalLocation;
    }

    public int getMaximumPoolSize() {
        return maximumPoolSize;
    }

    public void setMaximumPoolSize(int maximumPoolSize) {
        this.maximumPoolSize = maximumPoolSize;
    }
}
