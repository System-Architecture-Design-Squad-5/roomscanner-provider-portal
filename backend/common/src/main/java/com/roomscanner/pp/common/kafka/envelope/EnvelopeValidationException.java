package com.roomscanner.pp.common.kafka.envelope;

import java.util.List;

/** The envelope breaks a contract rule. Consumers send such messages to the DLQ. */
public class EnvelopeValidationException extends RuntimeException {

    private final List<String> problems;

    public EnvelopeValidationException(List<String> problems) {
        super("Invalid envelope: " + String.join("; ", problems));
        this.problems = List.copyOf(problems);
    }

    public EnvelopeValidationException(String problem) {
        this(List.of(problem));
    }

    public List<String> problems() {
        return problems;
    }
}
