package com.roomscanner.pp.booking.web;

import com.roomscanner.pp.booking.application.ApprovalService;
import com.roomscanner.pp.booking.application.BookingWorkflowService;
import com.roomscanner.pp.booking.application.CancellationService;
import com.roomscanner.pp.booking.application.dto.BookingDecisions;
import com.roomscanner.pp.booking.application.dto.BookingWorkflow;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * BookingController (T44 "Receptionist API"): the receptionist's workflow lists, booking details, archive and
 * decisions, at the paths the booking frontend calls ({@code bookingService}: {@code GET /bookings/{id}},
 * {@code POST /bookings/{id}/approve · /cancel}, {@code POST /bookings/archive}). The gateway checks the access
 * token and sets {@code X-Provider-Id}, removing any value the client sends.
 */
@RestController
class BookingController {

    private static final String PROVIDER = "X-Provider-Id";

    private final ApprovalService approvals;
    private final CancellationService cancellations;
    private final BookingWorkflowService workflow;

    BookingController(ApprovalService approvals, CancellationService cancellations,
                      BookingWorkflowService workflow) {
        this.approvals = approvals;
        this.cancellations = cancellations;
        this.workflow = workflow;
    }

    /** One tab of the booking board, newest first ({@code ?tab=PENDING_APPROVAL} by default). */
    @GetMapping("/bookings")
    BookingWorkflow.Page list(@RequestHeader(value = PROVIDER, required = false) String providerId,
                              @RequestParam(required = false) BookingWorkflow.Tab tab,
                              @RequestParam(required = false) UUID branchId,
                              @RequestParam(required = false) Integer limit,
                              @RequestParam(required = false) String cursor) {
        return workflow.list(provider(providerId), tab, branchId, limit, cursor);
    }

    /** The number of bookings in each tab. */
    @GetMapping("/bookings/counts")
    BookingWorkflow.Counts counts(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                  @RequestParam(required = false) UUID branchId) {
        return workflow.counts(provider(providerId), branchId);
    }

    @GetMapping("/bookings/{bookingId}")
    BookingWorkflow.Detail detail(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                  @PathVariable UUID bookingId) {
        return workflow.detail(provider(providerId), bookingId);
    }

    /** Moves finished bookings to the archived view (PP-ROOM-M02). */
    @PostMapping("/bookings/archive")
    BookingWorkflow.ArchiveResult archive(@RequestHeader(value = PROVIDER, required = false) String providerId,
                                          @Valid @RequestBody BookingWorkflow.ArchiveRequest request) {
        return workflow.archive(provider(providerId), request);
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
