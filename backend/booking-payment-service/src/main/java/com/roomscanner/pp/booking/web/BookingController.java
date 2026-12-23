package com.roomscanner.pp.booking.web;

import com.roomscanner.pp.booking.application.ApprovalService;
import com.roomscanner.pp.booking.application.CancellationService;
import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * BookingController (T44 "Receptionist API"): the receptionist's decisions on a booking, at the paths the booking
 * frontend calls ({@code bookingService}: {@code POST /bookings/{id}/approve · /cancel}). The gateway checks the
 * access token and sets {@code X-Provider-Id}, removing any value the client sends.
 */
@RestController
class BookingController {

    private static final String PROVIDER = "X-Provider-Id";

    private final ApprovalService approvals;
    private final CancellationService cancellations;

    BookingController(ApprovalService approvals, CancellationService cancellations) {
        this.approvals = approvals;
        this.cancellations = cancellations;
    }

    @PostMapping("/bookings/{bookingId}/approve")
    BookingDecisions.Outcome approve(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                     @PathVariable UUID bookingId) {
        return approvals.approve(provider(providerId), bookingId);
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    BookingDecisions.Outcome cancel(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                    @PathVariable UUID bookingId,
                                    @Valid @RequestBody(required = false) BookingDecisions.CancelRequest request) {
        return cancellations.cancelByReceptionist(provider(providerId), bookingId,
                request == null ? null : request.reason());
    }

    private static UUID provider(String header) {
        if (header != null && !header.isBlank()) {
            try {
                return UUID.fromString(header.trim());
            } catch (IllegalArgumentException ignored) {
                // falls through to 401
            }
        }
        throw new ApiException(CommonErrorCode.UNAUTHORIZED, "Sign in to manage bookings");
    }
}
