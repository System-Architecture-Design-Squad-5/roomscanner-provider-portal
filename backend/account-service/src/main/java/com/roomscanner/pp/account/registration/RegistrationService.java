package com.roomscanner.pp.account.registration;

import com.roomscanner.pp.account.activation.ActivationTokens;
import com.roomscanner.pp.account.identity.AccountShard;
import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.account.registration.RegistrationRepository.PendingAccount;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class RegistrationService {

    private final RegistrationRepository repository;

    RegistrationService(RegistrationRepository repository) {
        this.repository = repository;
    }

    /**
     * Prepares credentials before opening the write transaction, so password hashing doesn't hold a
     * database connection. The account remains inactive; this operation doesn't send email.
     *
     * @param input local registration request
     * @return internal handoff containing the token for activation delivery
     * @throws com.roomscanner.pp.common.error.ApiException if validation or identifier reservation fails
     */
    public PendingRegistration register(LocalRegistration input) {
        RegistrationValidator.Validated validated = RegistrationValidator.validate(input);
        int shardNo = AccountShard.forNormalizedEmail(validated.email());
        UUID providerId = UUID.randomUUID();
        // TODO: Bound password work across registration and local login before either route is public.
        String passwordHash = PasswordHashes.hash(validated.password());
        ActivationTokens.Issued token = ActivationTokens.issue(Instant.now());

        repository.insertPendingAccount(new PendingAccount(providerId, shardNo, validated.email(), validated.phone(),
                validated.countryOfResidence(), validated.companyName(), validated.address(), passwordHash),
                token.digest(), token.expiresAt());

        // TODO: Add confirmation that checks expiry and consumes the token in the same transaction as activation.
        // TODO: Deliver the link with retry or resend support, then expose registration with a token-free response.
        return new PendingRegistration(providerId, shardNo, validated.email(), token.value(), token.expiresAt());
    }

    /**
     * Internal handoff for activation email delivery. Contains a secret; never serialize it as an API response.
     *
     * @param providerId stored account ID
     * @param shardNo shard needed to locate the token at redemption
     * @param email normalized delivery address
     * @param activationToken raw token for the activation link
     * @param expiresAt deadline for redeeming the link
     */
    public record PendingRegistration(UUID providerId, int shardNo, String email, String activationToken, Instant expiresAt) {
        @Override
        public String toString() {
            return "PendingRegistration[providerId=" + providerId + ", shardNo=" + shardNo + "]";
        }
    }
}
