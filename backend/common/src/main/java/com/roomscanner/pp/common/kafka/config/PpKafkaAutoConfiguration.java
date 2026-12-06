package com.roomscanner.pp.common.kafka.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.pp.common.kafka.consumer.DlqPublisher;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeListenerSupport;
import com.roomscanner.pp.common.kafka.consumer.EnvelopeResponder;
import com.roomscanner.pp.common.kafka.consumer.ProcessedStore;
import com.roomscanner.pp.common.kafka.consumer.RedisProcessedStore;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeFactory;
import com.roomscanner.pp.common.kafka.envelope.EnvelopeJson;
import com.roomscanner.pp.common.kafka.requestreply.KafkaRequester;
import com.roomscanner.pp.common.kafka.requestreply.PendingStore;
import com.roomscanner.pp.common.kafka.requestreply.RedisPendingStore;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

/**
 * Wires PP's Kafka support when the service has {@code spring-kafka}.
 *
 * <p>Squad cluster ({@code pp.kafka.squad.*}, on by default): replaces Spring Boot's default Kafka beans, so a
 * plain {@code @KafkaListener} and an injected {@code KafkaTemplate<String, String>} use the squad broker with
 * the contract's settings and DLQ handling. With Redis present it also adds {@link EnvelopeResponder} and
 * {@link KafkaRequester}.
 *
 * <p>PMS cluster ({@code pp.kafka.pms.enabled=true}): beans named {@code pmsKafkaTemplate} and
 * {@code pmsListenerContainerFactory} ({@code @KafkaListener(containerFactory = "pmsListenerContainerFactory")}).
 */
@AutoConfiguration(after = {JacksonAutoConfiguration.class, RedisAutoConfiguration.class},
        before = KafkaAutoConfiguration.class)
@ConditionalOnClass(KafkaTemplate.class)
@EnableConfigurationProperties(PpKafkaProperties.class)
public class PpKafkaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public EnvelopeJson envelopeJson(ObjectProvider<ObjectMapper> objectMapper) {
        return new EnvelopeJson(objectMapper.getIfAvailable(ObjectMapper::new));
    }

    @Bean
    @ConditionalOnMissingBean
    public EnvelopeFactory envelopeFactory(PpKafkaProperties properties) {
        return new EnvelopeFactory(properties.getSquad().getSource(), Clock.systemUTC());
    }

    @Bean
    @ConditionalOnMissingBean
    public EnvelopeListenerSupport envelopeListenerSupport(EnvelopeJson json) {
        return new EnvelopeListenerSupport(json);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "pp.kafka.squad", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class SquadCluster {

        @Bean("kafkaProducerFactory")
        @Primary
        ProducerFactory<String, String> kafkaProducerFactory(PpKafkaProperties properties) {
            return KafkaClusterConfig.producerFactory(properties.getSquad(), "squad");
        }

        @Bean("kafkaTemplate")
        @Primary
        KafkaTemplate<String, String> kafkaTemplate(
                @Qualifier("kafkaProducerFactory") ProducerFactory<String, String> producerFactory) {
            return new KafkaTemplate<>(producerFactory);
        }

        @Bean("kafkaConsumerFactory")
        @Primary
        ConsumerFactory<String, String> kafkaConsumerFactory(PpKafkaProperties properties) {
            return KafkaClusterConfig.consumerFactory(properties.getSquad(), "squad");
        }

        @Bean("squadDlqPublisher")
        DlqPublisher squadDlqPublisher(@Qualifier("kafkaTemplate") KafkaTemplate<String, String> template,
                EnvelopeJson json) {
            return new DlqPublisher(template, json.mapper(), Clock.systemUTC());
        }

        @Bean("kafkaListenerContainerFactory")
        @Primary
        ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
                PpKafkaProperties properties,
                @Qualifier("kafkaConsumerFactory") ConsumerFactory<String, String> consumerFactory,
                @Qualifier("squadDlqPublisher") DlqPublisher dlq) {
            PpKafkaProperties.Cluster squad = properties.getSquad();
            return KafkaClusterConfig.listenerFactory(squad, consumerFactory,
                    KafkaClusterConfig.errorHandler(squad, dlq));
        }
    }

    /** Needs Cache Redis: replay cache for responders, pending records for requesters. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(StringRedisTemplate.class)
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnProperty(prefix = "pp.kafka.squad", name = "enabled", havingValue = "true", matchIfMissing = true)
    static class SquadMessaging {

        @Bean
        @ConditionalOnMissingBean
        ProcessedStore processedStore(StringRedisTemplate redis, EnvelopeJson json) {
            return new RedisProcessedStore(redis, json.mapper());
        }

        @Bean
        @ConditionalOnMissingBean
        PendingStore pendingStore(StringRedisTemplate redis, EnvelopeJson json) {
            return new RedisPendingStore(redis, json.mapper(), Clock.systemUTC());
        }

        @Bean
        @ConditionalOnMissingBean
        EnvelopeResponder envelopeResponder(@Qualifier("kafkaTemplate") KafkaTemplate<String, String> template,
                EnvelopeFactory factory, EnvelopeJson json, ProcessedStore processedStore) {
            return new EnvelopeResponder(template, factory, json, processedStore);
        }

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean
        KafkaRequester kafkaRequester(@Qualifier("kafkaTemplate") KafkaTemplate<String, String> template,
                EnvelopeFactory factory, EnvelopeJson json, PendingStore pendingStore, PpKafkaProperties properties) {
            return new KafkaRequester(template, factory, json, pendingStore, properties.getSquad().getPartnerSource(),
                    properties.getInstanceId(), properties.getPendingPollInterval());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "pp.kafka.pms", name = "enabled", havingValue = "true")
    static class PmsCluster {

        @Bean("pmsProducerFactory")
        ProducerFactory<String, String> pmsProducerFactory(PpKafkaProperties properties) {
            return KafkaClusterConfig.producerFactory(properties.getPms(), "pms");
        }

        @Bean("pmsKafkaTemplate")
        KafkaTemplate<String, String> pmsKafkaTemplate(
                @Qualifier("pmsProducerFactory") ProducerFactory<String, String> producerFactory) {
            return new KafkaTemplate<>(producerFactory);
        }

        @Bean("pmsConsumerFactory")
        ConsumerFactory<String, String> pmsConsumerFactory(PpKafkaProperties properties) {
            return KafkaClusterConfig.consumerFactory(properties.getPms(), "pms");
        }

        @Bean("pmsDlqPublisher")
        DlqPublisher pmsDlqPublisher(@Qualifier("pmsKafkaTemplate") KafkaTemplate<String, String> template,
                EnvelopeJson json) {
            return new DlqPublisher(template, json.mapper(), Clock.systemUTC());
        }

        @Bean("pmsListenerContainerFactory")
        ConcurrentKafkaListenerContainerFactory<String, String> pmsListenerContainerFactory(
                PpKafkaProperties properties,
                @Qualifier("pmsConsumerFactory") ConsumerFactory<String, String> consumerFactory,
                @Qualifier("pmsDlqPublisher") DlqPublisher dlq) {
            PpKafkaProperties.Cluster pms = properties.getPms();
            return KafkaClusterConfig.listenerFactory(pms, consumerFactory, KafkaClusterConfig.errorHandler(pms, dlq));
        }
    }
}
