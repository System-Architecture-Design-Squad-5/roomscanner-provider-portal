package com.roomscanner.pp.catalogue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A room's permanent ID (data model {@code RoomIdentity}). It outlives the active {@link Room} row, so the ID and
 * the references to it stay valid when the room is moved to the archive (PP-ROOM-S04).
 */
@Entity
@Table(name = "room_identity")
public class RoomIdentity {

    @Id
    @Column(name = "room_id")
    private UUID roomId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "country", nullable = false, length = 2)
    private String country;

    protected RoomIdentity() {
        // for JPA
    }

    public RoomIdentity(UUID roomId, String country) {
        this.roomId = roomId;
        this.country = country;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public String getCountry() {
        return country;
    }
}
