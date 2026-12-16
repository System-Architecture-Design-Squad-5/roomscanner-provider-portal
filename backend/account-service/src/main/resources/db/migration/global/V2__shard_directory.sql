CREATE TABLE shard_directory (
    -- Namespaced normalized identifier, e.g. email:provider@example.com or phone:+6512345678.
    lookup_key VARCHAR(260) PRIMARY KEY,
    -- The account is in the selected shard, not in the global schema.
    provider_id UUID NOT NULL,
    shard_no SMALLINT NOT NULL CHECK (shard_no IN (0, 1))
);
