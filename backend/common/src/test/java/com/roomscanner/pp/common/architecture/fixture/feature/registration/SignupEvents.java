package com.roomscanner.pp.common.architecture.fixture.feature.registration;

import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;

/** Violation: a class-level Kafka listener outside the {@code kafka} package. */
@KafkaListener(topics = "pp.signup.events")
public class SignupEvents {

    @KafkaHandler
    public void on(String message) {
    }
}
