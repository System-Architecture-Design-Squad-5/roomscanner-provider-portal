CREATE TABLE country_shard (country CHAR(2) PRIMARY KEY, shard TEXT NOT NULL);
INSERT INTO country_shard VALUES ('VN', 'shard_vn'), ('SG', 'shard_sg');
