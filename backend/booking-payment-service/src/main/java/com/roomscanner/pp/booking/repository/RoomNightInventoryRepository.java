package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.RoomNightInventory;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for {@code RoomNightInventory}, in the shard set in {@code ShardContext} by the caller. Nights are
 * {@code [from, to)}: the check-out date is not a night of the stay.
 */
public interface RoomNightInventoryRepository extends JpaRepository<RoomNightInventory, RoomNightInventory.Key> {

    /** Creates a zero row for every night in {@code [from, to)} that has none yet. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO room_night_inventory (room_id, stay_date, country)
            SELECT :roomId, night::date, :country
            FROM generate_series(CAST(:from AS date), CAST(:to AS date) - 1, interval '1 day') AS night
            ON CONFLICT (room_id, stay_date) DO NOTHING""")
    int createMissingNights(@Param("roomId") UUID roomId, @Param("country") String country,
                            @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select n from RoomNightInventory n
            where n.roomId = :roomId and n.stayDate >= :from and n.stayDate < :to""")
    List<RoomNightInventory> findNights(@Param("roomId") UUID roomId, @Param("from") LocalDate from,
                                        @Param("to") LocalDate to);

    /** Adds {@code delta} (negative to release) to the held rooms of every night in {@code [from, to)}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RoomNightInventory n set n.heldQuantity = n.heldQuantity + :delta
            where n.roomId = :roomId and n.stayDate >= :from and n.stayDate < :to""")
    int addHeld(@Param("roomId") UUID roomId, @Param("from") LocalDate from, @Param("to") LocalDate to,
                @Param("delta") int delta);

    /** Turns {@code quantity} held rooms into reserved rooms on every night in {@code [from, to)} (a booking). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RoomNightInventory n
            set n.heldQuantity = n.heldQuantity - :quantity, n.reservedQuantity = n.reservedQuantity + :quantity
            where n.roomId = :roomId and n.stayDate >= :from and n.stayDate < :to""")
    int moveHeldToReserved(@Param("roomId") UUID roomId, @Param("from") LocalDate from, @Param("to") LocalDate to,
                           @Param("quantity") int quantity);

    /** Gives back {@code quantity} reserved rooms on every night in {@code [from, to)} (a cancellation, D-08). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RoomNightInventory n set n.reservedQuantity = n.reservedQuantity - :quantity
            where n.roomId = :roomId and n.stayDate >= :from and n.stayDate < :to""")
    int releaseReserved(@Param("roomId") UUID roomId, @Param("from") LocalDate from, @Param("to") LocalDate to,
                        @Param("quantity") int quantity);
}
