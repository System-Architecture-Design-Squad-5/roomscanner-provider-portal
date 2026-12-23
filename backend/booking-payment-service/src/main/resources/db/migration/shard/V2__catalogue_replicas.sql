-- booking's copies of catalogue's branches and rooms (data model: BranchInfo, RoomInventory), kept up to date from
-- pp.room.events.v1 so booking never reads catalogue's database (BE-U03). Stored in the branch's country shard.

CREATE TABLE branch_info (
    branch_id       uuid          PRIMARY KEY,
    provider_id     uuid          NOT NULL,
    branch_name     varchar(150)  NOT NULL,
    address_line    varchar(255)  NOT NULL,
    city            varchar(100)  NOT NULL,
    country         char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    time_zone       varchar(40)   NOT NULL,
    branch_phone    varchar(16),
    check_in_time   time,
    check_out_time  time
);
CREATE INDEX idx_branch_info_provider ON branch_info (provider_id);

CREATE TABLE room_inventory (
    room_id                uuid          PRIMARY KEY,
    branch_id              uuid          NOT NULL REFERENCES branch_info (branch_id),
    room_name              varchar(150)  NOT NULL,
    price_per_night_minor  bigint        NOT NULL CHECK (price_per_night_minor >= 0),
    total_quantity         int           NOT NULL CHECK (total_quantity >= 1),
    max_occupancy          int           NOT NULL CHECK (max_occupancy >= 1),
    archived               boolean       NOT NULL DEFAULT false
);
CREATE INDEX idx_room_inventory_branch ON room_inventory (branch_id);
