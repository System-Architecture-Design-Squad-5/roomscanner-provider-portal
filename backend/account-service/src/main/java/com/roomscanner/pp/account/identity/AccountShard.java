package com.roomscanner.pp.account.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

public final class AccountShard {

    private AccountShard() {
    }

    /**
     * Chooses where to place an account, not where an existing account is stored.
     *
     * @param normalizedEmail canonical email used as the rendezvous key
     * @return stable shard number for the write
     */
    public static int forNormalizedEmail(String normalizedEmail) {
        return select(normalizedEmail, 0, 1);
    }

    /**
     * Resolves a vetted SQL identifier; schema names cannot be bound as query parameters.
     *
     * @param shardNo stable account shard number
     * @return schema name configured for the shard
     * @throws IllegalArgumentException if the shard number is unknown
     */
    public static String schemaName(int shardNo) {
        return switch (shardNo) {
            case 0 -> "shard_0";
            case 1 -> "shard_1";
            default -> throw new IllegalArgumentException("Unknown account shard: " + shardNo);
        };
    }

    /** A candidate's score depends only on its stable ID and the email, not on the other candidates. */
    static int select(String normalizedEmail, int... shardIds) {
        if (shardIds.length == 0) {
            throw new IllegalArgumentException("At least one account shard is required");
        }
        MessageDigest hash = sha256();
        byte[] email = normalizedEmail.getBytes(StandardCharsets.UTF_8);
        int winner = shardIds[0];
        byte[] highestScore = null;
        for (int shardId : shardIds) {
            hash.update(email);
            hash.update((byte) 0);
            byte[] score = hash.digest(("shard_" + shardId).getBytes(StandardCharsets.UTF_8));
            int order = highestScore == null ? 1 : Arrays.compareUnsigned(score, highestScore);
            if (order > 0 || (order == 0 && shardId < winner)) {
                highestScore = score;
                winner = shardId;
            }
        }
        return winner;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
