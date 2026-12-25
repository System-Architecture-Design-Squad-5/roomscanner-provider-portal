-- Room listings (data model: RoomIdentity, Room, RoomAmenity; PP-ROOM-S02, S03, S06, M01).
-- room_identity keeps the room's ID when the room is archived (PP-ROOM-S04, #239 adds archived_room).

CREATE TABLE room_identity (
    room_id  uuid     PRIMARY KEY,
    country  char(2)  NOT NULL CHECK (country IN ('VN', 'SG'))
);

CREATE TABLE room (
    room_id                uuid          PRIMARY KEY REFERENCES room_identity (room_id),
    branch_id              uuid          NOT NULL REFERENCES branch (branch_id),
    country                char(2)       NOT NULL CHECK (country IN ('VN', 'SG')),
    name                   varchar(150)  NOT NULL,
    room_type              varchar(20)   NOT NULL CHECK (room_type IN ('BUNK_BED', 'SINGLE_TWIN_BED', 'DOUBLE_BED')),
    max_occupancy          int           NOT NULL CHECK (max_occupancy >= 1),
    total_quantity         int           NOT NULL CHECK (total_quantity >= 1),
    price_per_night_minor  bigint        NOT NULL CHECK (price_per_night_minor >= 0),
    description            varchar(2000) NOT NULL,
    size_sqm               numeric(6, 1) CHECK (size_sqm > 0),
    bed_count              int           NOT NULL CHECK (bed_count >= 1)
);
CREATE INDEX idx_room_branch ON room (branch_id);

-- The seven contract amenities (api-contract 02-shared-types, decision D-02).
CREATE TABLE room_amenity (
    room_id  uuid        NOT NULL REFERENCES room (room_id) ON DELETE CASCADE,
    amenity  varchar(30) NOT NULL CHECK (amenity IN ('FREE_WIFI', 'KITCHEN', 'WASHING_MACHINE', 'PETS_ALLOWED',
                                                     'PRIVATE_BATHROOM', 'AIR_CONDITIONING', 'DISABLED_FACILITIES')),
    PRIMARY KEY (room_id, amenity)
);
