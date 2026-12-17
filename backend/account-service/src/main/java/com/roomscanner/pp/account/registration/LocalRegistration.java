package com.roomscanner.pp.account.registration;

/** Unvalidated local registration input. Both password fields contain plaintext; do not log this request. */
public record LocalRegistration(
        String email,
        String phone,
        String countryOfResidence,
        String companyName,
        String address,
        String password,
        String repeatPassword) {

    @Override
    public String toString() {
        return "LocalRegistration[redacted]";
    }
}
