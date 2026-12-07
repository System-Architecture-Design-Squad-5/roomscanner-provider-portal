package com.roomscanner.pp.common.kafka.config;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Kafka settings for PP's two clusters.
 *
 * <ul>
 *   <li>{@code pp.kafka.squad.*}: the squad broker (CP ↔ PP {@code rs.*} topics and PP-internal {@code pp.*}
 *       topics). On by default.</li>
 *   <li>{@code pp.kafka.pms.*}: the cross-squad PMS broker. Off until PMS phase B.</li>
 * </ul>
 *
 * <pre>
 * pp.kafka:
 *   squad:
 *     bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS}
 *     security-protocol: ${KAFKA_SECURITY_PROTOCOL}   # PLAINTEXT locally, SASL_SSL deployed
 *     sasl-username: ${KAFKA_SASL_USERNAME:}
 *     sasl-password: ${KAFKA_SASL_PASSWORD:}
 * </pre>
 */
@ConfigurationProperties("pp.kafka")
public class PpKafkaProperties {

    /** This instance's ID, stored as {@code waiterInstanceId} in pending records. Random per start by default. */
    private String instanceId = UUID.randomUUID().toString();

    /** How often a waiting request checks Redis for a reply consumed by another instance. */
    private Duration pendingPollInterval = Duration.ofMillis(250);

    private Cluster squad = new Cluster(true, "PP", "CP");

    private Cluster pms = new Cluster(false, null, null);

    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    public Duration getPendingPollInterval() {
        return pendingPollInterval;
    }

    public void setPendingPollInterval(Duration pendingPollInterval) {
        this.pendingPollInterval = pendingPollInterval;
    }

    public Cluster getSquad() {
        return squad;
    }

    public void setSquad(Cluster squad) {
        this.squad = squad;
    }

    public Cluster getPms() {
        return pms;
    }

    public void setPms(Cluster pms) {
        this.pms = pms;
    }

    /** One Kafka cluster. */
    public static class Cluster {

        private boolean enabled;

        /** Comma-separated {@code host:port} list. */
        private String bootstrapServers;

        /** {@code PLAINTEXT} (local) or {@code SASL_SSL} (deployed). */
        private String securityProtocol = "PLAINTEXT";

        private String saslMechanism = "SCRAM-SHA-512";

        private String saslUsername;

        private String saslPassword;

        /** {@code source} written into our envelopes. */
        private String source;

        /** {@code source} expected on the partner's replies. */
        private String partnerSource;

        /** Consumer threads per listener. Topics have 6 partitions. */
        private int listenerConcurrency = 1;

        /** Start {@code @KafkaListener}s with the application. Tests without a broker set this to false. */
        private boolean autoStartup = true;

        /** Local retries before a record goes to {@code <topic>.dlq} (the contract says 3). */
        private int localRetries = 3;

        private Duration retryBackoff = Duration.ofMillis(200);

        /** Extra Kafka client properties, e.g. {@code ssl.truststore.location}. */
        private Map<String, String> properties = new HashMap<>();

        public Cluster() {
        }

        Cluster(boolean enabled, String source, String partnerSource) {
            this.enabled = enabled;
            this.source = source;
            this.partnerSource = partnerSource;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isAutoStartup() {
            return autoStartup;
        }

        public void setAutoStartup(boolean autoStartup) {
            this.autoStartup = autoStartup;
        }

        public String getBootstrapServers() {
            return bootstrapServers;
        }

        public void setBootstrapServers(String bootstrapServers) {
            this.bootstrapServers = bootstrapServers;
        }

        public String getSecurityProtocol() {
            return securityProtocol;
        }

        public void setSecurityProtocol(String securityProtocol) {
            this.securityProtocol = securityProtocol;
        }

        public String getSaslMechanism() {
            return saslMechanism;
        }

        public void setSaslMechanism(String saslMechanism) {
            this.saslMechanism = saslMechanism;
        }

        public String getSaslUsername() {
            return saslUsername;
        }

        public void setSaslUsername(String saslUsername) {
            this.saslUsername = saslUsername;
        }

        public String getSaslPassword() {
            return saslPassword;
        }

        public void setSaslPassword(String saslPassword) {
            this.saslPassword = saslPassword;
        }

        public String getSource() {
            return source;
        }

        public void setSource(String source) {
            this.source = source;
        }

        public String getPartnerSource() {
            return partnerSource;
        }

        public void setPartnerSource(String partnerSource) {
            this.partnerSource = partnerSource;
        }

        public int getListenerConcurrency() {
            return listenerConcurrency;
        }

        public void setListenerConcurrency(int listenerConcurrency) {
            this.listenerConcurrency = listenerConcurrency;
        }

        public int getLocalRetries() {
            return localRetries;
        }

        public void setLocalRetries(int localRetries) {
            this.localRetries = localRetries;
        }

        public Duration getRetryBackoff() {
            return retryBackoff;
        }

        public void setRetryBackoff(Duration retryBackoff) {
            this.retryBackoff = retryBackoff;
        }

        public Map<String, String> getProperties() {
            return properties;
        }

        public void setProperties(Map<String, String> properties) {
            this.properties = properties;
        }
    }
}
