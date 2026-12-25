package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.common.types.BookingStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The JPQL behind {@link BookingWorkflowQueries}; the optional filters are added only when given. */
class BookingWorkflowQueriesImpl implements BookingWorkflowQueries {

    /** Booking → its quote → the quote's room → the room's branch, which names the provider. */
    private static final String OWNED = """
            from Booking b, Quote q, RoomInventory r, BranchInfo bi
            where q.quoteId = b.quoteId and r.roomId = q.roomId and bi.branchId = r.branchId
              and bi.providerId = :providerId""";

    private final EntityManager em;

    BookingWorkflowQueriesImpl(EntityManager em) {
        this.em = em;
    }

    @Override
    public List<BookingWorkflowRow> findWorkflowPage(UUID providerId, UUID branchId, boolean archived,
                                                     BookingStatus status, Instant afterCreated, UUID afterId,
                                                     int limit) {
        StringBuilder jpql = new StringBuilder("""
                select new com.roomscanner.pp.booking.repository.BookingWorkflowRow(
                    b, q, p, r.roomName, bi.branchId, bi.branchName)
                from Booking b, Quote q, Payment p, RoomInventory r, BranchInfo bi
                where q.quoteId = b.quoteId and p.quoteId = b.quoteId and r.roomId = q.roomId
                  and bi.branchId = r.branchId and bi.providerId = :providerId
                  and b.archivedFromWorkflow = :archived""");
        if (branchId != null) {
            jpql.append(" and bi.branchId = :branchId");
        }
        if (status != null) {
            jpql.append(" and b.status = :status");
        }
        if (afterCreated != null) {
            jpql.append(" and (b.createdAt < :afterCreated or (b.createdAt = :afterCreated and b.bookingId < :afterId))");
        }
        jpql.append(" order by b.createdAt desc, b.bookingId desc");

        TypedQuery<BookingWorkflowRow> query = em.createQuery(jpql.toString(), BookingWorkflowRow.class)
                .setParameter("providerId", providerId)
                .setParameter("archived", archived)
                .setMaxResults(limit);
        if (branchId != null) {
            query.setParameter("branchId", branchId);
        }
        if (status != null) {
            query.setParameter("status", status);
        }
        if (afterCreated != null) {
            query.setParameter("afterCreated", afterCreated).setParameter("afterId", afterId);
        }
        return query.getResultList();
    }

    @Override
    public Map<BookingStatus, Long> countActiveByStatus(UUID providerId, UUID branchId) {
        TypedQuery<Object[]> query = em.createQuery("select b.status, count(b) " + OWNED
                + " and b.archivedFromWorkflow = false" + (branchId == null ? "" : " and bi.branchId = :branchId")
                + " group by b.status", Object[].class).setParameter("providerId", providerId);
        if (branchId != null) {
            query.setParameter("branchId", branchId);
        }
        Map<BookingStatus, Long> counts = new EnumMap<>(BookingStatus.class);
        for (Object[] row : query.getResultList()) {
            counts.put((BookingStatus) row[0], (Long) row[1]);
        }
        return counts;
    }

    @Override
    public long countArchived(UUID providerId, UUID branchId) {
        TypedQuery<Long> query = em.createQuery("select count(b) " + OWNED + " and b.archivedFromWorkflow = true"
                + (branchId == null ? "" : " and bi.branchId = :branchId"), Long.class)
                .setParameter("providerId", providerId);
        if (branchId != null) {
            query.setParameter("branchId", branchId);
        }
        return query.getSingleResult();
    }

    @Override
    public List<OwnedBooking> findOwned(UUID providerId, Collection<UUID> bookingIds) {
        return em.createQuery("""
                        select new com.roomscanner.pp.booking.repository.BookingWorkflowQueries$OwnedBooking(
                            b.bookingId, b.status, b.archivedFromWorkflow)
                        """ + OWNED + " and b.bookingId in :ids", OwnedBooking.class)
                .setParameter("providerId", providerId)
                .setParameter("ids", bookingIds)
                .getResultList();
    }
}
