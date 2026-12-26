package com.roomscanner.pp.account.identity;

import com.roomscanner.pp.common.error.ErrorDetail;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The local registration and replacement password rules, without normalization. */
public final class PasswordPolicy {

    private static final Pattern SPECIAL_CHARACTER = Pattern.compile("[\\p{P}\\p{S}]");

    private PasswordPolicy() {
    }

    public static List<ErrorDetail> errors(String password, String repeatPassword) {
        List<ErrorDetail> errors = new ArrayList<>(2);
        if (password != null && password.length() > PasswordHashes.MAX_PASSWORD_LENGTH) {
            errors.add(new ErrorDetail("password", "Password is too long (limit: 256 UTF-16 code units)."));
        } else if (password == null || password.codePointCount(0, password.length()) < 8
                || password.codePoints().noneMatch(Character::isDigit)
                || password.codePoints().noneMatch(Character::isUpperCase)
                || !SPECIAL_CHARACTER.matcher(password).find()) {
            errors.add(new ErrorDetail("password",
                    "Use at least 8 characters with a digit, uppercase letter and special character."));
        }
        if (repeatPassword == null || repeatPassword.isEmpty()
                || repeatPassword.length() > PasswordHashes.MAX_PASSWORD_LENGTH || !repeatPassword.equals(password)) {
            errors.add(new ErrorDetail("repeatPassword", "Repeat the password exactly."));
        }
        return List.copyOf(errors);
    }
}
