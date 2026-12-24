-- Signed-in requests know the provider ID only; this finds the account's shard without probing the shards.
CREATE INDEX shard_directory_provider_idx ON shard_directory (provider_id);
