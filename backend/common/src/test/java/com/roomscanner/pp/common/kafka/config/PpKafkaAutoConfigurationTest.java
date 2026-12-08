package com.roomscanner.pp.common.kafka.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.roomscanner.pp.common.kafka.consumer.EnvelopeResponder;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.requestreply.KafkaRequester;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ContainerProperties;

/** Bean wiring only: no broker or Redis is contacted. */
class PpKafkaAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, RedisAutoConfiguration.class,
                    PpKafkaAutoConfiguration.class, KafkaAutoConfiguration.class))
            .withPropertyValues("pp.kafka.squad.bootstrap-servers=localhost:1");

    @Test
    void squadClusterReplacesBootDefaults() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(EnvelopeFactory.class).source()).isEqualTo("PP");
            assertThat(ctx.getBeansOfType(KafkaTemplate.class)).containsOnlyKeys("kafkaTemplate");
            @SuppressWarnings("unchecked")
            ConcurrentKafkaListenerContainerFactory<String, String> factory =
                    ctx.getBean("kafkaListenerContainerFactory", ConcurrentKafkaListenerContainerFactory.class);
            assertThat(factory.getContainerProperties().getAckMode()).isEqualTo(ContainerProperties.AckMode.RECORD);
            assertThat(producerConfig(ctx, "kafkaProducerFactory"))
                    .containsEntry("acks", "all")
                    .containsEntry("enable.idempotence", true);
            assertThat(ctx).hasSingleBean(EnvelopeResponder.class).hasSingleBean(KafkaRequester.class);
            assertThat(ctx).doesNotHaveBean("pmsKafkaTemplate");
        });
    }

    @Test
    void pmsClusterIsSeparateWhenEnabled() {
        runner.withPropertyValues("pp.kafka.pms.enabled=true", "pp.kafka.pms.bootstrap-servers=localhost:2",
                "pp.kafka.pms.security-protocol=SASL_SSL", "pp.kafka.pms.sasl-username=5-pp",
                "pp.kafka.pms.sasl-password=secret").run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasBean("pmsKafkaTemplate").hasBean("pmsListenerContainerFactory");
                    assertThat(producerConfig(ctx, "pmsProducerFactory"))
                            .containsEntry("bootstrap.servers", "localhost:2")
                            .containsEntry("sasl.mechanism", "SCRAM-SHA-512");
                    // The squad template stays the default injection target.
                    KafkaTemplate<?, ?> squadTemplate = ctx.getBean(KafkaTemplate.class);
                    assertThat(squadTemplate.getProducerFactory().getConfigurationProperties())
                            .containsEntry("bootstrap.servers", "localhost:1");
                });
    }

    @Test
    void withoutRedisThereIsNoRequesterOrResponder() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class,
                        PpKafkaAutoConfiguration.class, KafkaAutoConfiguration.class))
                .withPropertyValues("pp.kafka.squad.bootstrap-servers=localhost:1")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).doesNotHaveBean(KafkaRequester.class).doesNotHaveBean(EnvelopeResponder.class);
                });
    }

    @Test
    void missingBootstrapServersFailsClearly() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PpKafkaAutoConfiguration.class, KafkaAutoConfiguration.class))
                .run(ctx -> assertThat(ctx).hasFailed().getFailure()
                        .rootCause().hasMessageContaining("pp.kafka.squad.bootstrap-servers is not set"));
    }

    private static Map<String, Object> producerConfig(ApplicationContext ctx, String beanName) {
        ProducerFactory<?, ?> factory = ctx.getBean(beanName, ProducerFactory.class);
        return factory.getConfigurationProperties();
    }
}
