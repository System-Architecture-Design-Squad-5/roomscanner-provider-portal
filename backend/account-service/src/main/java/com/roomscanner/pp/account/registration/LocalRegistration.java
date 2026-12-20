package com.roomscanner.pp.account.registration;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

/** Unvalidated local registration input. Both password fields contain plaintext; do not log this request. */
public record LocalRegistration(
        @JsonDeserialize(using = RegistrationTextDeserializer.class) String email,
        @JsonDeserialize(using = RegistrationTextDeserializer.class) String phone,
        @JsonDeserialize(using = RegistrationTextDeserializer.class) String countryOfResidence,
        @JsonDeserialize(using = RegistrationTextDeserializer.class) String companyName,
        @JsonDeserialize(using = RegistrationTextDeserializer.class) String address,
        @JsonDeserialize(using = RegistrationTextDeserializer.class) String password,
        @JsonDeserialize(using = RegistrationTextDeserializer.class) String repeatPassword) {

    @Override
    public String toString() {
        return "LocalRegistration[redacted]";
    }
}
