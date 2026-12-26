package com.roomscanner.pp.account.login;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LocalLoginIdentifierTest {

    @ParameterizedTest
    @CsvSource({"' HOTEL@EXAMPLE.COM ', email:hotel@example.com", "' +6501234567 ', phone:+6501234567"})
    void usesTheSameNamespacedKeyAsRegistration(String input, String key) {
        assertThat(LocalLoginIdentifier.parse(input)).map(LocalLoginIdentifier::directoryKey).contains(key);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "hotel.example.com", "+9991234", "6501234567"})
    void doesNotProduceADirectoryKeyForInvalidInput(String input) {
        assertThat(LocalLoginIdentifier.parse(input)).isEmpty();
    }
}
