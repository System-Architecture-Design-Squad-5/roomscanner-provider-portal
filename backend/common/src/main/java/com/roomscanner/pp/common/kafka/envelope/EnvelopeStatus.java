package com.roomscanner.pp.common.kafka.envelope;

/** Envelope {@code status}. Present on responses only (04-kafka.md §1). */
public enum EnvelopeStatus {
    OK,
    ERROR
}
