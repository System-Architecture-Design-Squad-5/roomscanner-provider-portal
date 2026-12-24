package com.roomscanner.pp.account.web;

import com.roomscanner.pp.account.profile.ProviderProfile;
import com.roomscanner.pp.account.profile.ProviderProfileService;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in provider's own account. The gateway checks the access token and sets {@code X-Provider-Id},
 * removing any value the client sends.
 */
@RestController
class AccountController {

    private final ProviderProfileService profiles;

    AccountController(ProviderProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/accounts/me")
    ResponseEntity<ProviderProfile> me(@RequestHeader(value = "X-Provider-Id", required = false) String providerId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.get(provider(providerId)));
    }

    private static UUID provider(String header) {
        try {
            return UUID.fromString(header == null ? "" : header.trim());
        } catch (IllegalArgumentException invalid) {
            throw new ApiException(CommonErrorCode.UNAUTHORIZED, "Sign in to continue.");
        }
    }
}
