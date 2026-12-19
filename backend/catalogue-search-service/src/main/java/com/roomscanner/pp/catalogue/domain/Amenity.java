package com.roomscanner.pp.catalogue.domain;

/**
 * The seven amenities a room can have (api-contract 02-shared-types {@code Amenity}, decision D-02): the four named
 * by PP-ROOM-S06 and the three CP filters on. Fixed values, never free text (PP-ROOM-M01).
 */
public enum Amenity {
    FREE_WIFI,
    KITCHEN,
    WASHING_MACHINE,
    PETS_ALLOWED,
    PRIVATE_BATHROOM,
    AIR_CONDITIONING,
    DISABLED_FACILITIES
}
