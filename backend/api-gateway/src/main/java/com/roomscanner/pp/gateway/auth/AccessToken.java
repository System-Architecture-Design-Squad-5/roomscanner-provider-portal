package com.roomscanner.pp.gateway.auth;

import java.time.Instant;

/** The claims the gateway uses from a valid access token. */
public record AccessToken(String providerId, String tokenId, Instant expiresAt) {
}
