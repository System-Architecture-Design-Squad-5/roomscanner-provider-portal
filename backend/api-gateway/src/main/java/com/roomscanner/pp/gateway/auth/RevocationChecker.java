package com.roomscanner.pp.gateway.auth;

import reactor.core.publisher.Mono;

/** Has this token been revoked (logout, password change)? */
public interface RevocationChecker {

    Mono<Boolean> isRevoked(String tokenId);
}
