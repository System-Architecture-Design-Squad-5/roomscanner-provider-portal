package com.roomscanner.pp.account.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LoginIdentifiersTest {

    @Test
    void normalizesEmailAndChecksThe254CharacterLimit() {
        assertThat(LoginIdentifiers.normalizeEmail(" A_Z-9@Host_Name.TLD "))
                .contains("a_z-9@host_name.tld");

        String maxLength = "a".repeat(250) + "@b.c";
        assertThat(LoginIdentifiers.normalizeEmail(maxLength)).contains(maxLength);
        assertThat(LoginIdentifiers.normalizeEmail("a" + maxLength)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"a.b@c.de", "a+b@c.de", "a@@b.c", "a@localhost", "a@b..c", "a@b.c.", "é@b.c"})
    void rejectsInvalidRegistrationEmails(String input) {
        assertThat(LoginIdentifiers.normalizeEmail(input)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"+12", " +650 ", "+6512345678", "+65123456789012", "+358123456789012"})
    void acceptsCallingCodesWithOneToTwelveSubscriberDigits(String input) {
        assertThat(LoginIdentifiers.normalizePhone(input)).contains(input.strip());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"+65", "+999123", "+651234567890123", "+12345678901234", "6512345678", "+65 12345678"})
    void rejectsInvalidCallingCodesAndSubscriberLengths(String input) {
        assertThat(LoginIdentifiers.normalizePhone(input)).isEmpty();
    }
}
