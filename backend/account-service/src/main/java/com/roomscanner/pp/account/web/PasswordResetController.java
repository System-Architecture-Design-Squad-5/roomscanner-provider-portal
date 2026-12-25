package com.roomscanner.pp.account.web;

import com.roomscanner.pp.account.reset.PasswordResetRequests;
import com.roomscanner.pp.account.reset.PasswordResetService;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(name = "pp.password-reset.enabled", havingValue = "true")
@RequestMapping(path = "/auth/password-reset", consumes = MediaType.APPLICATION_JSON_VALUE)
public class PasswordResetController {

    private final PasswordResetRequests requests;
    private final PasswordResetService service;

    PasswordResetController(PasswordResetRequests requests, PasswordResetService service) {
        this.requests = requests;
        this.service = service;
    }

    /** Accepted means the request was received, not that the account exists or an email was sent. */
    @PostMapping("/request")
    ResponseEntity<Void> request(@RequestBody ResetRequest input) {
        requests.enqueue(input.email());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/confirm")
    ResponseEntity<ConfirmationResponse> confirm(@RequestBody ResetConfirmation input) {
        if (input.shardNo() == null) {
            throw invalidLink();
        }
        PasswordResetService.Result result;
        try {
            result = service.confirm(input.shardNo(), input.token(), input.password(), input.repeatPassword());
        } catch (DataAccessException unavailable) {
            // Database exception messages can include request data. Return a generic service error instead.
            throw new ApiException(CommonErrorCode.SERVICE_UNAVAILABLE, "Password reset is temporarily unavailable.");
        }
        if (result == PasswordResetService.Result.INVALID_LINK) {
            throw invalidLink();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ConfirmationResponse(result));
    }

    private static ApiException invalidLink() {
        return new ApiException(CommonErrorCode.VALIDATION_ERROR, "This password reset link is invalid or no longer usable.");
    }

    record ResetConfirmation(Integer shardNo, String token, String password, String repeatPassword) {
        @Override
        public String toString() {
            return "ResetConfirmation[redacted]";
        }
    }

    record ConfirmationResponse(PasswordResetService.Result status) { }

    record ResetRequest(String email) {
        @Override
        public String toString() {
            return "ResetRequest[redacted]";
        }
    }
}
