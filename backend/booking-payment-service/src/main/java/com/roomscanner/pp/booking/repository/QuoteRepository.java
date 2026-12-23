package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.Quote;
import com.roomscanner.pp.booking.domain.QuoteStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Data access for {@code Quote}, in the shard set in {@code ShardContext} by the caller. */
public interface QuoteRepository extends JpaRepository<Quote, UUID> {

    /** The customer's active hold on this room, if any (one at most: {@code uq_quote_one_active_hold}). */
    @Query("""
            select q from Quote q
            where q.sourcePlatform = :sourcePlatform and q.customerId = :customerId and q.roomId = :roomId
              and q.status = com.roomscanner.pp.booking.domain.QuoteStatus.ACTIVE""")
    Optional<Quote> findActiveHold(@Param("sourcePlatform") String sourcePlatform,
                                   @Param("customerId") String customerId, @Param("roomId") UUID roomId);

    /** Active holds on this room whose 15 minutes are over. */
    @Query("""
            select q from Quote q
            where q.roomId = :roomId and q.status = com.roomscanner.pp.booking.domain.QuoteStatus.ACTIVE
              and q.holdExpiresAt <= :now""")
    List<Quote> findOverdueHolds(@Param("roomId") UUID roomId, @Param("now") Instant now);

    /** IDs of active holds whose 15 minutes are over, oldest first (the sweeper). */
    @Query("""
            select q.quoteId from Quote q
            where q.status = com.roomscanner.pp.booking.domain.QuoteStatus.ACTIVE and q.holdExpiresAt <= :now
            order by q.holdExpiresAt""")
    List<UUID> findOverdueQuoteIds(@Param("now") Instant now, Pageable page);

    /**
     * Moves the quote from {@code ACTIVE} to {@code to}. Returns 1 if it was active, 0 if something else already
     * moved it: only the caller that gets 1 may release or consume the hold, so that happens once.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Quote q set q.status = :to
            where q.quoteId = :quoteId and q.status = com.roomscanner.pp.booking.domain.QuoteStatus.ACTIVE""")
    int leaveActive(@Param("quoteId") UUID quoteId, @Param("to") QuoteStatus to);

    /** The quote's room, without loading the quote (so a later read, after locking the room, is fresh). */
    @Query("select q.roomId from Quote q where q.quoteId = :quoteId")
    Optional<UUID> findRoomIdOf(@Param("quoteId") UUID quoteId);
}
