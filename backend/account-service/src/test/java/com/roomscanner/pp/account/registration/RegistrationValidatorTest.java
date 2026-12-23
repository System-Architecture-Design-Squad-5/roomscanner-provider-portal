package com.roomscanner.pp.account.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import com.roomscanner.pp.common.error.ErrorDetail;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RegistrationValidatorTest {

    @Test
    void validatesAndNormalizesRegistrationInput() {
        LocalRegistration request = registration(" ALPHA@EXAMPLE.COM ", "Power1! ", "Power1! ");
        RegistrationValidator.Validated registration = RegistrationValidator.validate(request);

        assertThat(registration.email()).isEqualTo("alpha@example.com");
        assertThat(registration.phone()).isEqualTo("+6512345678");
        assertThat(registration.countryOfResidence()).isEqualTo("VN");
        assertThat(registration.companyName()).isEqualTo("Room Co");
        assertThat(registration.address()).isEqualTo("12 Main St");
        assertThat(registration.password()).isEqualTo("Power1! ");
        assertThat(request.toString()).doesNotContain("Power1!");
        assertThat(registration.toString()).doesNotContain("Power1!");
    }

    @Test
    void reportsEachMissingField() {
        assertThatThrownBy(() -> RegistrationValidator.validate(new LocalRegistration(null, null, null, null,
                null, null, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR);
                    assertThat(e.details()).extracting(ErrorDetail::field).containsExactlyInAnyOrder(
                            "email", "phone", "countryOfResidence", "companyName", "address", "password", "repeatPassword");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"Abcde1!", "abcdef1!", "Abcdefg!", "Abcdef1 "})
    void requiresEveryPasswordRule(String password) {
        assertInvalidField(registration("hotel@example.com", password, password), "password");
    }

    @Test
    void confirmationIsComparedWithoutTrimming() {
        assertInvalidField(registration("hotel@example.com", "Power1!! ", "Power1!!"), "repeatPassword");
    }

    @Test
    void validatesResidenceCountryAndProfileFieldLengths() {
        LocalRegistration request = new LocalRegistration("hotel@example.com", "+6512345678", "ZZ", "a".repeat(151),
                "b".repeat(256), "Power1!!", "Power1!!");
        assertInvalidField(request, "countryOfResidence", "companyName", "address");
    }

    private static LocalRegistration registration(String email, String password, String confirmation) {
        return new LocalRegistration(email, " +6512345678 ", " vn ", " Room Co ", " 12 Main St ", password, confirmation);
    }

    private static void assertInvalidField(LocalRegistration request, String... fields) {
        assertThatThrownBy(() -> RegistrationValidator.validate(request))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR);
                    assertThat(e.details()).extracting(ErrorDetail::field).containsExactlyInAnyOrder(fields);
                });
    }
}
