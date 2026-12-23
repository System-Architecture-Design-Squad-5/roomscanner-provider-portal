package com.roomscanner.pp.booking.repository;

import com.roomscanner.pp.booking.domain.PaymentBinding;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data access for {@code PaymentBinding}. The table is {@code global.payment_binding}, reachable from any shard's
 * connection, so it can be written in the booking's transaction.
 */
public interface PaymentBindingRepository extends JpaRepository<PaymentBinding, PaymentBinding.Key> {
}
