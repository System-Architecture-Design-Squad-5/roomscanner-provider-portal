package com.roomscanner.pp.account.registration;

/** Fields submitted to register a local account. Never log a registration request. */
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
