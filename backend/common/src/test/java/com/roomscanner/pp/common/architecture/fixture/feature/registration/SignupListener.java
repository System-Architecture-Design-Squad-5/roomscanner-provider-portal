package com.roomscanner.pp.common.architecture.fixture.feature.registration;

import org.springframework.kafka.annotation.KafkaListener;

/** Violation: a method-level Kafka listener outside the {@code kafka} package. */
public class SignupListener {

    @KafkaListener(topics = "pp.signup")
    @KafkaListener(topics = "pp.signup.retry")
    public void on(String message) {
    }
}
