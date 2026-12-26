package com.roomscanner.pp.account.login;

import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class LoginRouting {

    private final LoginDirectory directory;
    private final LoginRouteCache cache;

    LoginRouting(LoginDirectory directory, LoginRouteCache cache) {
        this.directory = directory;
        this.cache = cache;
    }

    /** Resolves either identifier through Auth Redis, refilling only positive results from the global directory. */
    Optional<Target> resolve(String input) {
        return LocalLoginIdentifier.parse(input).flatMap(identifier -> cache.find(identifier)
                .map(location -> new Target(identifier, location, true))
                .or(() -> directory.find(identifier).map(location -> {
                    cache.remember(identifier, location);
                    return new Target(identifier, location, false);
                })));
    }

    /** A mismatched cache entry is rejected now and looked up again on the next attempt. */
    void invalidateCached(Target target) {
        if (target.cached()) {
            cache.forgetIfUnchanged(target.identifier(), target.location());
        }
    }

    record Target(LocalLoginIdentifier identifier, LoginLocation location, boolean cached) { }
}
