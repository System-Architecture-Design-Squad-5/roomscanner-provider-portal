package com.roomscanner.pp.account.reset;

import com.roomscanner.pp.account.identity.PasswordHashes;
import com.roomscanner.pp.account.login.AccountLockout;
import java.net.URI;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
class PasswordResetConfiguration {

    @Bean
    PasswordResetService.LockoutCleanup passwordResetLockoutCleanup(AccountLockout lockout) {
        return lockout::clearAfterPasswordReset;
    }

    @Bean(defaultCandidate = false)
    @ConditionalOnProperty(name = "pp.password-reset.enabled", havingValue = "true")
    ThreadPoolTaskExecutor passwordResetMailExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("password-reset-mail-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(8);
        return executor;
    }

    @Bean(defaultCandidate = false)
    @ConditionalOnProperty(name = "pp.password-reset.enabled", havingValue = "true")
    ThreadPoolTaskExecutor passwordResetRequestExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("password-reset-request-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(16);
        return executor;
    }

    @Bean
    @ConditionalOnProperty(name = "pp.password-reset.enabled", havingValue = "true")
    PasswordResetRequests passwordResetRequests(PasswordResetService service,
            @Qualifier("passwordResetRequestExecutor") ThreadPoolTaskExecutor executor) {
        return new PasswordResetRequests(service, executor);
    }

    @Bean
    @ConditionalOnProperty(name = "pp.password-reset.enabled", havingValue = "true")
    PasswordResetService passwordResetService(PasswordResetRepository repository, PasswordHashes passwords,
            PasswordResetService.LockoutCleanup cleanup, JavaMailSender sender, Clock clock,
            @Qualifier("passwordResetMailExecutor") ThreadPoolTaskExecutor executor,
            @Value("${pp.activation.mail-from}") String from,
            @Value("${pp.activation.frontend-origin}") URI frontendOrigin) {
        var delivery = new PasswordResetMailDelivery(sender, executor, clock, from, frontendOrigin);
        return new PasswordResetService(repository, passwords, delivery, cleanup);
    }
}
