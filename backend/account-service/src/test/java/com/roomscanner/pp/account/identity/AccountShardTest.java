package com.roomscanner.pp.account.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AccountShardTest {

    @ParameterizedTest
    @CsvSource({"alpha@example.com, 1", "hotel@example.com, 0"})
    void pinsShardPlacementRegardlessOfCandidateOrder(String normalizedEmail, int shardNo) {
        assertThat(AccountShard.forNormalizedEmail(normalizedEmail)).isEqualTo(shardNo);
        assertThat(AccountShard.select(normalizedEmail, 1, 0)).isEqualTo(shardNo);
    }

    @ParameterizedTest
    @CsvSource({"alpha@example.com, 1", "hotel@example.com, 2"})
    void addingAShardKeepsTheOldWinnerUnlessTheNewShardWins(String normalizedEmail, int shardNo) {
        assertThat(AccountShard.select(normalizedEmail, 0, 1, 2)).isEqualTo(shardNo);
    }
}
