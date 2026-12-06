package com.roomscanner.pp.common.support;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;

/** The same Jackson setup as a Spring Boot service. */
public final class TestJson {

    private TestJson() {
    }

    public static EnvelopeJson envelopeJson() {
        return new EnvelopeJson(JsonMapper.builder().findAndAddModules().build());
    }
}
