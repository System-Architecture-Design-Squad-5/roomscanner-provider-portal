package com.roomscanner.pp.account.login;

import static com.roomscanner.pp.account.login.LocalAuthentication.Rejection.ACCOUNT_LOCKED;
import static com.roomscanner.pp.account.login.LocalAuthentication.Rejection.INVALID_CREDENTIALS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.common.error.ApiException;
import com.roomscanner.pp.common.error.CommonErrorCode;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.RedisConnectionFailureException;

@ExtendWith(MockitoExtension.class)
class LocalAuthenticationTest {

    private static final String EMAIL = "login@example.com";
    private static final String PASSWORD = "Provider42!";
    private static final String HASH = "stored-hash";

    private final UUID providerId = UUID.randomUUID();
    private final LoginRouting.Target target = new LoginRouting.Target(LocalLoginIdentifier.parse(EMAIL).orElseThrow(),
            new LoginLocation(providerId, 1), true);

    @Mock
    LoginRouting routing;
    @Mock
    LoginAccountRepository accounts;
    @Mock
    AccountLockout lockout;
    @Mock
    PasswordHashes passwords;

    private LocalAuthentication authentication;

    @BeforeEach
    void setup() {
        authentication = new LocalAuthentication(routing, accounts, passwords, lockout);
    }

    @Test
    void unknownIdentifierNeverQueriesShardOrTouchesLockoutState() {
        when(routing.resolve(EMAIL)).thenReturn(Optional.empty());
        assertThat(authentication.authenticate(EMAIL, PASSWORD)).isEqualTo(INVALID_CREDENTIALS);
        verifyNoInteractions(accounts, lockout, passwords);
    }

    @Test
    void oversizedPasswordNeverStartsRoutingOrHashing() {
        assertThat(authentication.authenticate(EMAIL, "x".repeat(PasswordHashes.MAX_PASSWORD_LENGTH + 1)))
                .isEqualTo(INVALID_CREDENTIALS);
        verifyNoInteractions(routing, accounts, lockout, passwords);
    }

    @Test
    void staleTargetIsRejectedWithoutCheckingAnotherAccountOrCountingAFailure() {
        when(routing.resolve(EMAIL)).thenReturn(Optional.of(target));
        when(accounts.find(target)).thenReturn(Optional.empty());
        assertThat(authentication.authenticate(EMAIL, PASSWORD)).isEqualTo(INVALID_CREDENTIALS);
        verify(routing).invalidateCached(target);
        verifyNoInteractions(lockout, passwords);
    }

    @Test
    void existingLockSkipsPasswordVerification() {
        activeTarget();
        when(lockout.isLocked(providerId)).thenReturn(true);
        assertThat(authentication.authenticate(EMAIL, PASSWORD)).isEqualTo(ACCOUNT_LOCKED);
        verifyNoInteractions(passwords);
    }

    @Test
    void lockReachedDuringHashingDeniesEvenTheCorrectPassword() {
        activeTarget();
        when(lockout.isLocked(providerId)).thenReturn(false, true);
        when(passwords.matches(PASSWORD, HASH)).thenReturn(true);
        assertThat(authentication.authenticate(EMAIL, PASSWORD)).isEqualTo(ACCOUNT_LOCKED);
    }

    @Test
    void unavailableLockBeforeOrAfterHashingCannotYieldAPrincipal() {
        activeTarget();
        var unavailable = new RedisConnectionFailureException("test outage");
        when(lockout.isLocked(providerId)).thenThrow(unavailable).thenReturn(false).thenThrow(unavailable);
        assertUnavailable();
        verifyNoInteractions(passwords);
        when(passwords.matches(PASSWORD, HASH)).thenReturn(true);
        assertUnavailable();
    }

    @Test
    void failureToRecordWrongPasswordIsTemporarilyUnavailable() {
        activeTarget();
        when(lockout.recordFailure(providerId)).thenThrow(new RedisConnectionFailureException("test outage"));
        assertUnavailable();
    }

    @Test
    void directoryFailureIsNotAnInvalidCredentialResponse() {
        when(routing.resolve(EMAIL)).thenThrow(new DataAccessResourceFailureException("test outage"));
        assertUnavailable();
        verifyNoInteractions(accounts, lockout, passwords);
    }

    @Test
    void passwordWorkExhaustionIsNotCountedAsWrongPassword() {
        activeTarget();
        var saturated = new ApiException(CommonErrorCode.RATE_LIMITED, "Password processing is busy.");
        when(passwords.matches(PASSWORD, HASH)).thenThrow(saturated);
        assertThatThrownBy(() -> authentication.authenticate(EMAIL, PASSWORD)).isSameAs(saturated);
        verify(lockout).isLocked(providerId);
        verifyNoMoreInteractions(lockout);
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> authentication.authenticate(EMAIL, PASSWORD)).isInstanceOfSatisfying(
                ApiException.class,
                failure -> assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE));
    }

    private void activeTarget() {
        when(routing.resolve(EMAIL)).thenReturn(Optional.of(target));
        when(accounts.find(target)).thenReturn(Optional.of(new LoginAccountRepository.Credentials(true, HASH)));
    }
}
