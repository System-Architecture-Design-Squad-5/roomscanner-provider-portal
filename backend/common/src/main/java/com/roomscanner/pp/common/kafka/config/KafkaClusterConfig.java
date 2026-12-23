package com.roomscanner.pp.common.kafka.config;

import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.SaslConfigs;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.StringUtils;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Builds producer, consumer and listener factories for one {@link PpKafkaProperties.Cluster}, with the
 * contract's delivery settings (04-kafka.md §5):
 *
 * <ul>
 *   <li>producer {@code acks=all}, {@code enable.idempotence=true};</li>
 *   <li>consumer {@code enable.auto.commit=false}; the container commits each offset after the listener
 *       returns ({@code AckMode.RECORD}), i.e. after processing;</li>
 *   <li>3 local retries, then the record goes to {@code <topic>.dlq} and its offset is committed.</li>
 * </ul>
 *
 * Message values are JSON strings; {@code EnvelopeJson} converts them.
 */
public final class KafkaClusterConfig {

    private KafkaClusterConfig() {
    }

    public static Map<String, Object> clientProperties(PpKafkaProperties.Cluster cluster, String name) {
        if (!StringUtils.hasText(cluster.getBootstrapServers())) {
            throw new IllegalStateException("pp.kafka." + name + ".bootstrap-servers is not set");
        }
        Map<String, Object> props = new HashMap<>();
        props.put(CommonClientConfigs.BOOTSTRAP_SERVERS_CONFIG, cluster.getBootstrapServers());
        props.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, cluster.getSecurityProtocol());
        if (cluster.getSecurityProtocol() != null && cluster.getSecurityProtocol().startsWith("SASL")) {
            props.put(SaslConfigs.SASL_MECHANISM, cluster.getSaslMechanism());
            props.put(SaslConfigs.SASL_JAAS_CONFIG,
                    "org.apache.kafka.common.security.scram.ScramLoginModule required username=\""
                            + cluster.getSaslUsername() + "\" password=\"" + cluster.getSaslPassword() + "\";");
        }
        props.putAll(cluster.getProperties());
        return props;
    }

    public static ProducerFactory<String, String> producerFactory(PpKafkaProperties.Cluster cluster, String name) {
        Map<String, Object> props = clientProperties(cluster, name);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        return new DefaultKafkaProducerFactory<>(props);
    }

    public static ConsumerFactory<String, String> consumerFactory(PpKafkaProperties.Cluster cluster, String name) {
        Map<String, Object> props = clientProperties(cluster, name);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        return new DefaultKafkaConsumerFactory<>(props);
    }

    public static DefaultErrorHandler errorHandler(PpKafkaProperties.Cluster cluster, ConsumerRecordRecoverer dlq) {
        DefaultErrorHandler handler = new DefaultErrorHandler(dlq,
                new FixedBackOff(cluster.getRetryBackoff().toMillis(), cluster.getLocalRetries()));
        handler.setCommitRecovered(true);
        return handler;
    }

    public static ConcurrentKafkaListenerContainerFactory<String, String> listenerFactory(
            PpKafkaProperties.Cluster cluster, ConsumerFactory<String, String> consumerFactory,
            DefaultErrorHandler errorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setConcurrency(cluster.getListenerConcurrency());
        factory.setAutoStartup(cluster.isAutoStartup());
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        factory.setCommonErrorHandler(errorHandler);
        return factory;
    }
}
