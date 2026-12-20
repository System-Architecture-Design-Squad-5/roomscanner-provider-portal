package com.roomscanner.pp.account.activation;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
class ActivationConfiguration {
    @Bean
    Clock accountClock() {
        return Clock.systemUTC();
    }

    // This executor is dedicated to SMTP; leave Spring Boot's default application executor alone.
    @Bean(defaultCandidate = false)
    ThreadPoolTaskExecutor activationMailExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("activation-mail-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(8);
        return executor;
    }
}
