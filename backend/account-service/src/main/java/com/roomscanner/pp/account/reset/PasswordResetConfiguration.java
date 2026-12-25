package com.roomscanner.pp.account.reset;

import com.roomscanner.pp.account.login.AccountLockout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PasswordResetConfiguration {

    @Bean
    PasswordResetService.LockoutCleanup passwordResetLockoutCleanup(AccountLockout lockout) {
        return lockout::clearAfterPasswordReset;
    }
}
