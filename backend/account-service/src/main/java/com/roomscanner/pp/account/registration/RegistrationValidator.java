package com.roomscanner.pp.account.registration;

import com.roomscanner.pp.account.identity.LoginIdentifiers;
import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class RegistrationValidator {

    private static final Set<String> RESIDENCE_COUNTRIES = Set.of(Locale.getISOCountries());
    private static final Pattern COUNTRY_CODE = Pattern.compile("[A-Za-z]{2}");
    private static final Pattern SPECIAL_CHARACTER = Pattern.compile("[\\p{P}\\p{S}]");

    private RegistrationValidator() {
    }

    /**
     * Reports field errors together. Residence is independent of the phone calling code, and the
     * password and confirmation are compared without normalization.
     *
     * @param input local registration request before normalization
     * @return validated fields for account creation, without the password confirmation
     * @throws ApiException if any registration field is invalid
     */
    public static Validated validate(LocalRegistration input) {
        List<ErrorDetail> errors = new ArrayList<>();
        String email = LoginIdentifiers.normalizeEmail(input.email()).orElse(null);
        if (email == null) {
            errors.add(new ErrorDetail("email", "Use fewer than 255 characters and one @ with a dotted domain. "
                    + "Only letters, digits, hyphens and underscores are allowed in the local part and domain labels."));
        }
        String phone = LoginIdentifiers.normalizePhone(input.phone()).orElse(null);
        if (phone == null) {
            errors.add(new ErrorDetail("phone", "Use + followed by a valid calling code and 1 to 12 digits."));
        }
        String country = input.countryOfResidence() == null ? "" : input.countryOfResidence().strip();
        String countryCode = country.toUpperCase(Locale.ROOT);
        if (!COUNTRY_CODE.matcher(country).matches() || !RESIDENCE_COUNTRIES.contains(countryCode)) {
            errors.add(new ErrorDetail("countryOfResidence", "Select a valid country of residence."));
        }
        String companyName = validateText(input.companyName(), "companyName", 150, errors);
        String address = validateText(input.address(), "address", 255, errors);

        String password = input.password();
        if (password != null && password.length() > PasswordHashes.MAX_PASSWORD_LENGTH) {
            errors.add(new ErrorDetail("password", "Password is too long (limit: 256 UTF-16 code units)."));
        } else if (password == null || password.codePointCount(0, password.length()) < 8
                || password.codePoints().noneMatch(Character::isDigit)
                || password.codePoints().noneMatch(Character::isUpperCase)
                || !SPECIAL_CHARACTER.matcher(password).find()) {
            errors.add(new ErrorDetail("password",
                    "Use at least 8 characters with a digit, uppercase letter and special character."));
        }
        if (input.repeatPassword() == null || input.repeatPassword().isEmpty()
                || input.repeatPassword().length() > PasswordHashes.MAX_PASSWORD_LENGTH
                || !input.repeatPassword().equals(password)) {
            errors.add(new ErrorDetail("repeatPassword", "Repeat the password exactly."));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Invalid registration details.", errors);
        }
        return new Validated(email, phone, countryCode, companyName, address, password);
    }

    private static String validateText(String input, String field, int maxLength, List<ErrorDetail> errors) {
        String value = input == null ? "" : input.strip();
        if (value.isEmpty() || value.codePointCount(0, value.length()) > maxLength) {
            errors.add(new ErrorDetail(field, "Enter 1 to " + maxLength + " characters."));
        } else if (value.indexOf('\0') >= 0) {
            // PostgreSQL text values cannot contain NUL, even when it is escaped in JSON.
            errors.add(new ErrorDetail(field, "Do not include a NUL character."));
        }
        return value;
    }

    /** Normalized registration data. The password remains plaintext until hashed; do not log it. */
    public record Validated(
            String email,
            String phone,
            String countryOfResidence,
            String companyName,
            String address,
            String password) {

        @Override
        public String toString() {
            return "ValidatedRegistration[redacted]";
        }
    }
}
