package com.roomscanner.pp.account.login;

import com.roomscanner.pp.account.identity.LoginIdentifiers;
import java.util.Optional;

/** A local login identifier in the same canonical form used when registering an account. */
record LocalLoginIdentifier(Kind kind, String value) {

    enum Kind { EMAIL, PHONE }

    static Optional<LocalLoginIdentifier> parse(String input) {
        if (input != null && input.stripLeading().startsWith("+")) {
            return LoginIdentifiers.normalizePhone(input).map(phone -> new LocalLoginIdentifier(Kind.PHONE, phone));
        }
        return LoginIdentifiers.normalizeEmail(input).map(email -> new LocalLoginIdentifier(Kind.EMAIL, email));
    }

    String directoryKey() {
        return switch (kind) {
            case EMAIL -> "email:" + value;
            case PHONE -> "phone:" + value;
        };
    }

    @Override
    public String toString() {
        return "LocalLoginIdentifier[kind=" + kind + "]";
    }
}
