package com.roomscanner.pp.account.identity;

import com.google.i18n.phonenumbers.PhoneNumberUtil;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Canonical keys for local registration and email/phone login. */
public final class LoginIdentifiers {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9_-]+@[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)+");
    private static final Pattern INTERNATIONAL_PHONE = Pattern.compile("\\+[1-9][0-9]{1,14}");
    private static final Set<Integer> CALLING_CODES = PhoneNumberUtil.getInstance().getSupportedCallingCodes();

    private LoginIdentifiers() {
    }

    public static Optional<String> normalizeEmail(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String email = input.strip();
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            return Optional.empty();
        }
        return Optional.of(email.toLowerCase(Locale.ROOT));
    }

    public static Optional<String> normalizePhone(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String phone = input.strip();
        if (!INTERNATIONAL_PHONE.matcher(phone).matches()) {
            return Optional.empty();
        }
        String digits = phone.substring(1);
        // Recognize the calling code without applying national number rules or stripping subscriber zeroes.
        for (int prefixLength = 1; prefixLength <= Math.min(3, digits.length()); prefixLength++) {
            if (CALLING_CODES.contains(Integer.parseInt(digits, 0, prefixLength, 10))) {
                int subscriberLength = digits.length() - prefixLength;
                return subscriberLength >= 1 && subscriberLength <= 12 ? Optional.of(phone) : Optional.empty();
            }
        }
        return Optional.empty();
    }
}
