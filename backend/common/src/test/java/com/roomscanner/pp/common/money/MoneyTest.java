package com.roomscanner.pp.common.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void arithmeticStaysInMinorUnits() {
        Money night = Money.usd(4250);
        assertThat(night.times(3).minus(Money.usd(750))).isEqualTo(Money.usd(12000));
    }

    @Test
    void rejectsNegativeAmountsBadCurrenciesAndMixing() {
        assertThatThrownBy(() -> Money.usd(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Money(1, "usd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.usd(1).minus(Money.usd(2))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.usd(1).plus(new Money(1, "VND"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void jsonMatchesTheContract() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        assertThat(mapper.writeValueAsString(Money.usd(9000))).isEqualTo("{\"amountMinor\":9000,\"currency\":\"USD\"}");
        assertThat(mapper.readValue("{\"amountMinor\":9000,\"currency\":\"USD\"}", Money.class))
                .isEqualTo(Money.usd(9000));
    }
}
