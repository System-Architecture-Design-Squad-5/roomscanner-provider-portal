package com.roomscanner.pp.account.profile;

import java.util.UUID;

/** What a provider sees of its own account. Leaves out the password hash and payment account IDs (BE-M05). */
public record ProviderProfile(
        UUID providerId,
        String email,
        String phone,
        String countryOfResidence,
        String companyName,
        String address,
        String displayName,
        String logoUrl,
        AuthProvider authProvider) {

    /** A Google account has no local password. */
    public enum AuthProvider { LOCAL, GOOGLE }
}
