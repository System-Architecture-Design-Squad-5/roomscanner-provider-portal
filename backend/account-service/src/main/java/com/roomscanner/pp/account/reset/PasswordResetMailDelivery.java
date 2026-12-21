package com.roomscanner.pp.account.reset;

import java.net.URI;
import java.time.Clock;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Queues reset mail outside the request. Wire with a bounded reset-only executor when exposing the API. */
final class PasswordResetMailDelivery implements Consumer<PasswordResetRepository.Delivery> {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordResetMailDelivery.class);
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    private final JavaMailSender sender;
    private final TaskExecutor executor;
    private final Clock clock;
    private final String from;
    private final URI page;

    PasswordResetMailDelivery(JavaMailSender sender, TaskExecutor executor, Clock clock, String from, URI origin) {
        this.sender = Objects.requireNonNull(sender);
        this.executor = Objects.requireNonNull(executor);
        this.clock = Objects.requireNonNull(clock);
        this.from = Objects.requireNonNull(from);
        String host = origin.getHost();
        if (host == null || origin.getRawUserInfo() != null || origin.getRawQuery() != null || origin.getRawFragment() != null
                || (!origin.getRawPath().isEmpty() && !"/".equals(origin.getRawPath()))
                || (!"https".equals(origin.getScheme())
                    && !("http".equals(origin.getScheme()) && LOCAL_HOSTS.contains(host)))) {
            throw new IllegalArgumentException("Password reset requires a trusted HTTPS frontend origin (HTTP on loopback only)");
        }
        this.page = origin.resolve("/auth/reset-password");
    }

    @Override
    public void accept(PasswordResetRepository.Delivery delivery) {
        try {
            executor.execute(() -> send(delivery));
        } catch (TaskRejectedException full) {
            // Do not send synchronously or identify the recipient on a full queue.
            LOG.warn("Password reset mail was not queued");
        }
    }

    private void send(PasswordResetRepository.Delivery delivery) {
        if (!delivery.expiresAt().isAfter(clock.instant())) {
            return;
        }
        // The landing page reads the fragment; the web server does not receive the credential in the URL.
        String link = page + "#shard=" + delivery.shardNo() + "&token=" + delivery.credential();
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(delivery.email());
        message.setSubject("Reset your RoomScanner provider password");
        message.setText("Open the link below to choose a new password.\n\n" + link + "\n\n"
                + "This link expires at " + delivery.expiresAt() + ". If you did not request it, ignore this email.");
        try {
            sender.send(message);
        } catch (MailException unavailable) {
            LOG.warn("Password reset mail was not accepted by the mail transport");
        }
    }
}
