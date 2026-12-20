package com.roomscanner.pp.account.login;

import com.roomscanner.pp.account.identity.PasswordHashes;
import org.springframework.stereotype.Component;

/** Checks local credentials only; callers must still apply account lockout before signing in. */
@Component
class LocalPasswordVerifier {

    private final LoginAccountRepository accounts;
    private final LoginRouting routing;
    private final PasswordHashes passwords;

    LocalPasswordVerifier(LoginAccountRepository accounts, LoginRouting routing, PasswordHashes passwords) {
        this.accounts = accounts;
        this.routing = routing;
        this.passwords = passwords;
    }

    /** Reads the account before hashing so password verification does not hold a DB connection. */
    boolean matches(LoginRouting.Target target, String password) {
        if (password == null || password.isEmpty() || password.length() > PasswordHashes.MAX_PASSWORD_LENGTH) {
            return false;
        }
        var credentials = accounts.find(target);
        if (credentials.isEmpty()) {
            routing.invalidateCached(target);
            return false;
        }
        var account = credentials.get();
        return account.activated() && passwords.matches(password, account.passwordHash());
    }
}
