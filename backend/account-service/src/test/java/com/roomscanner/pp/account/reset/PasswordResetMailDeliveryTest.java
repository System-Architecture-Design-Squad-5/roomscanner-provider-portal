package com.roomscanner.pp.account.reset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class PasswordResetMailDeliveryTest {

    private static final Instant NOW = Instant.parse("2026-12-01T09:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String FROM = "no-reply@example.test";
    private static final String EMAIL = "provider@example.test";
    private static final String TOKEN = "pr1_test-credential";
    private static final URI ORIGIN = URI.create("https://provider.example.test");

    @Test
    void sendsOnlyOnTheWorkerAndKeepsTheCredentialInTheFragment() {
        var sender = mock(JavaMailSender.class);
        var queue = new ArrayList<Runnable>();
        var mail = new PasswordResetMailDelivery(sender, queue::add, CLOCK, FROM, ORIGIN);
        mail.accept(new PasswordResetRepository.Delivery(1, EMAIL, TOKEN, NOW.plusSeconds(90)));
        verifyNoInteractions(sender);
        assertThat(queue).hasSize(1);
        queue.getFirst().run();
        var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getTo()).containsExactly(EMAIL);
        assertThat(message.getValue().getText()).contains("https://provider.example.test/auth/reset-password#shard=1&token=" + TOKEN);
    }

    @Test
    void skipsExpiredDeliveriesAndNeverFallsBackToInlineSmtpWhenTheQueueIsFull() {
        var sender = mock(JavaMailSender.class);
        var mail = new PasswordResetMailDelivery(sender, Runnable::run, CLOCK, FROM, ORIGIN);
        mail.accept(new PasswordResetRepository.Delivery(1, EMAIL, TOKEN, NOW));
        var rejected = new PasswordResetMailDelivery(sender, task -> { throw new TaskRejectedException("queue full"); },
                CLOCK, FROM, ORIGIN);
        rejected.accept(new PasswordResetRepository.Delivery(1, EMAIL, TOKEN, NOW.plusSeconds(90)));
        verifyNoInteractions(sender);
    }

    @Test
    void configuredExecutorRejectsInsteadOfSendingOnTheCallerWhenFull() throws InterruptedException {
        var sender = mock(JavaMailSender.class);
        var executor = new PasswordResetConfiguration().passwordResetMailExecutor();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        executor.initialize();
        try {
            executor.execute(() -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                }
            });
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            for (int i = 0; i < 8; i++) {
                executor.execute(() -> { });
            }

            var mail = new PasswordResetMailDelivery(sender, executor, CLOCK, FROM, ORIGIN);
            mail.accept(new PasswordResetRepository.Delivery(1, EMAIL, TOKEN, NOW.plusSeconds(90)));
            assertThat(executor.getQueueSize()).isEqualTo(8);
            verifyNoInteractions(sender);
        } finally {
            release.countDown();
            executor.shutdown();
        }
    }

    @Test
    void rejectsInsecureAndPathBearingOrigins() {
        var sender = mock(JavaMailSender.class);
        for (String origin : new String[] {"http://provider.example.test", "https://provider.example.test/other",
                "https://alice@provider.example.test", "https://provider.example.test?from=elsewhere"}) {
            assertThatIllegalArgumentException().isThrownBy(() ->
                    new PasswordResetMailDelivery(sender, Runnable::run, CLOCK, FROM, URI.create(origin)));
        }
        new PasswordResetMailDelivery(sender, Runnable::run, CLOCK, FROM, URI.create("http://localhost:5173"));
    }
}
