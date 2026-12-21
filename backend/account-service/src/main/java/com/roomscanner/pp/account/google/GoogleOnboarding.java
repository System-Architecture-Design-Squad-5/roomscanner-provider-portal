package com.roomscanner.pp.account.google;

import com.roomscanner.pp.account.google.GoogleIdentityVerifier.VerifiedIdentity;
import com.roomscanner.pp.account.registration.RegistrationValidator;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/** Finishes account onboarding after Google identity verification, not after a client assertion. */
@Service
class GoogleOnboarding {

    private static final List<String> REQUIRED_FIELDS = List.of("phone", "countryOfResidence", "companyName", "address");
    private static final Duration LIFETIME = Duration.ofMinutes(15);
    private static final String PREFIX = "go1_";
    private static final Pattern FORMAT = Pattern.compile(PREFIX + "[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GoogleOnboardingRepository repository;
    private final Clock clock;

    GoogleOnboarding(GoogleOnboardingRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    Result begin(VerifiedIdentity identity) {
        return repository.find(identity.subject()).<Result>map(account -> account).orElseGet(() -> {
            String email = canonicalEmail(identity.email());
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String ticket = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            repository.issue(digest(ticket), identity.subject(), email, clock.instant().plus(LIFETIME));
            return new Pending(ticket, email, REQUIRED_FIELDS);
        });
    }

    Account complete(String ticket, String phone, String residence, String company, String address) {
        if (ticket == null || ticket.length() != PREFIX.length() + 43 || !FORMAT.matcher(ticket).matches()) {
            throw invalidTicket();
        }
        var profile = RegistrationValidator.validateProfile(phone, residence, company, address);
        try {
            return repository.complete(digest(ticket), profile).orElseThrow(GoogleOnboarding::invalidTicket);
        } catch (DuplicateKeyException e) {
            // A verified Google email is not permission to take over an existing local account.
            throw new ApiException(CommonErrorCode.STATE_CONFLICT, "Could not create the provider account with these details.");
        }
    }

    private static ApiException invalidTicket() {
        return new ApiException(CommonErrorCode.VALIDATION_ERROR, "Invalid or expired Google onboarding ticket.");
    }

    private static String canonicalEmail(String verifiedEmail) {
        String email = verifiedEmail.toLowerCase(Locale.ROOT);
        // Google is authoritative for the address. Guard storage, but do not apply the local signup regex.
        if (email.isBlank() || email.length() > 254 || email.codePoints().anyMatch(c -> Character.isWhitespace(c)
                || Character.isISOControl(c))) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Google did not provide a usable verified email.");
        }
        return email;
    }

    private static String digest(String ticket) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(ticket.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    sealed interface Result permits Account, Pending { }

    record Account(UUID providerId, int shardNo, String googleSubject) implements Result { }

    record Pending(String signUpToken, String email, List<String> missingFields) implements Result {
        @Override
        public String toString() {
            return "PendingGoogleOnboarding[redacted]";
        }
    }
}
