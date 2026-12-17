package com.roomscanner.pp.account.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

class PasswordHashesTest {

    @Test
    void saltsThePasswordAndVerifiesItExactly() {
        String password = "Provider42! ";
        String first = PasswordHashes.hash(password);
        String second = PasswordHashes.hash(password);

        assertThat(first).startsWith("$argon2id$v=19$m=19456,t=2,p=1$").doesNotContain(password).isNotEqualTo(second);
        assertThat(PasswordHashes.matches(password, first)).isTrue();
        assertThat(PasswordHashes.matches(password, second)).isTrue();
        assertThat(PasswordHashes.matches(password.strip(), first)).isFalse();
    }

    @Test
    void rejectsMissingUnknownAndMalformedHashes() {
        assertThat(PasswordHashes.matches("Provider42!", null)).isFalse();
        assertThat(PasswordHashes.matches("Provider42!", "{unknown}abc")).isFalse();
        assertThat(PasswordHashes.matches("Provider42!", "$argon2id$v=19$m=19456,t=2,p=1$not-a-hash")).isFalse();
    }

    @Test
    void rejectsAValidHashWithUnconfiguredWorkFactors() {
        String password = "Provider42!";
        String hash = new Argon2PasswordEncoder(16, 32, 1, 32 * 1024, 1).encode(password);

        assertThat(PasswordHashes.matches(password, hash)).isFalse();
    }
}
