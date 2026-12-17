package com.roomscanner.pp.account.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordHashesTest {

    private final PasswordHashes hashes = new PasswordHashes();

    @Test
    void saltsThePasswordAndVerifiesItExactly() {
        String password = "Provider42! ";
        String first = hashes.hash(password);
        String second = hashes.hash(password);

        assertThat(first).startsWith("$argon2id$v=19$m=19456,t=2,p=1$").doesNotContain(password).isNotEqualTo(second);
        assertThat(hashes.matches(password, first)).isTrue();
        assertThat(hashes.matches(password, second)).isTrue();
        assertThat(hashes.matches(password.strip(), first)).isFalse();
    }

    @Test
    void rejectsMissingUnknownAndMalformedHashes() {
        assertThat(hashes.matches("Provider42!", null)).isFalse();
        assertThat(hashes.matches("Provider42!", "{unknown}abc")).isFalse();
        assertThat(hashes.matches("Provider42!", "$argon2id$v=19$m=19456,t=2,p=1$not-a-hash")).isFalse();
    }

    @Test
    void rejectsAValidHashWithUnconfiguredWorkFactors() {
        String password = "Provider42!";
        String hash = new Argon2PasswordEncoder(16, 32, 1, 32 * 1024, 1).encode(password);

        assertThat(hashes.matches(password, hash)).isFalse();
    }

    @Test
    void hashAndVerificationShareSlotsAndFailuresReleaseThem() throws Exception {
        String password = "Provider42!";
        String encoded = hashes.hash(password);
        var encoder = mock(PasswordEncoder.class);
        var limited = new PasswordHashes(encoder);
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        when(encoder.encode(password)).thenAnswer(call -> {
            entered.countDown();
            assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
            return encoded;
        });
        when(encoder.matches(password, encoded)).thenAnswer(call -> {
            entered.countDown();
            assertThat(release.await(5, TimeUnit.SECONDS)).isTrue();
            throw new IllegalStateException("encoder failed");
        }).thenReturn(true);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var registration = pool.submit(() -> limited.hash(password));
            var login = pool.submit(() -> limited.matches(password, encoded));
            try {
                assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> limited.hash(password)).isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.RATE_LIMITED));
                assertThatThrownBy(() -> limited.matches(password, encoded)).isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.RATE_LIMITED));
            } finally {
                release.countDown();
            }
            assertThat(registration.get(5, TimeUnit.SECONDS)).isEqualTo(encoded);
            assertThatThrownBy(() -> login.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(IllegalStateException.class);
        }
        assertThat(limited.matches(password, encoded)).isTrue();
    }
}
