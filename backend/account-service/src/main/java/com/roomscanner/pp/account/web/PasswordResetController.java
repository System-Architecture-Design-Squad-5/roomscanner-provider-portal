package com.roomscanner.pp.account.web;

import com.roomscanner.pp.account.reset.PasswordResetRequests;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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

    PasswordResetController(PasswordResetRequests requests) {
        this.requests = requests;
    }

    /** Accepted means the request was received, not that the account exists or an email was sent. */
    @PostMapping("/request")
    ResponseEntity<Void> request(@RequestBody ResetRequest input) {
        requests.enqueue(input.email());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
    }

    record ResetRequest(String email) {
        @Override
        public String toString() {
            return "ResetRequest[redacted]";
        }
    }
}
