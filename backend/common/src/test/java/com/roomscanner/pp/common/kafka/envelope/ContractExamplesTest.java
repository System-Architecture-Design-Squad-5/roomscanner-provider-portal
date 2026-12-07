package com.roomscanner.pp.common.kafka.envelope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.common.support.TestJson;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Every example message in the squad AsyncAPI file (copied to {@code contract/asyncapi-examples.json}) must
 * pass our envelope rules and survive a read → write round trip unchanged.
 *
 * <p>When the contract changes, regenerate the fixture from {@code specs/asyncapi/roomscanner-kafka.yaml}.
 */
class ContractExamplesTest {

    private static final EnvelopeJson JSON = TestJson.envelopeJson();

    static Stream<Arguments> examples() throws IOException {
        try (InputStream in = ContractExamplesTest.class.getResourceAsStream("/contract/asyncapi-examples.json")) {
            JsonNode all = new ObjectMapper().readTree(in);
            List<Arguments> args = new ArrayList<>();
            all.forEach(e -> args.add(Arguments.of(
                    e.get("message").asText() + "/" + e.get("example").asText(),
                    MessageKind.valueOf(e.get("kind").asText()),
                    e.get("envelope"))));
            return args.stream();
        }
    }

    @Test
    void fixtureCoversEveryKind() throws IOException {
        assertThat(examples()).hasSizeGreaterThanOrEqualTo(72);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("examples")
    void exampleIsValidAndRoundTrips(String name, MessageKind kind, JsonNode original) throws IOException {
        Envelope<JsonNode> envelope = JSON.read(original.toString());

        assertThatCode(() -> EnvelopeValidator.validate(envelope, kind)).doesNotThrowAnyException();

        JsonNode written = JSON.mapper().readTree(JSON.write(envelope));
        assertThat(written).isEqualTo(original);
    }
}
