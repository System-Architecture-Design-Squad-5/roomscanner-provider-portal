package com.roomscanner.pp.account.activation;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ActivationConfiguration {
    @Bean
    Clock accountClock() {
        return Clock.systemUTC();
    }
}
