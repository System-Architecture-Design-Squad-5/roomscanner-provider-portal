package com.roomscanner.pp.account.activation;

import com.roomscanner.pp.account.identity.LoginIdentifiers;
import com.roomscanner.pp.account.registration.RegistrationService.PendingRegistration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

/** Sends activation mail outside the request. Attempts are queued in memory, not guaranteed. */
@Service
public class ActivationDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(ActivationDeliveryService.class);

    private final ActivationRepository repository;
    private final ActivationMail mail;
    private final TaskExecutor mailExecutor;

    ActivationDeliveryService(ActivationRepository repository, ActivationMail mail,
            @Qualifier("activationMailExecutor") TaskExecutor mailExecutor) {
        this.repository = repository;
        this.mail = mail;
        this.mailExecutor = mailExecutor;
    }

    /**
     * Submits the first send without waiting for SMTP. Call only after registration commits;
     * a missed send can be recovered by resend.
     *
     * @param pending committed registration and its in-memory delivery token
     */
    public void deliver(PendingRegistration pending) {
        enqueue(pending.email(), pending.shardNo(), pending.activationToken());
    }

    /**
     * Submits a fresh link if the account is pending and its cooldown has elapsed. Returning
     * normally does not disclose whether an account exists or a delivery was queued.
     *
     * @param email registration address before normalization
     */
    public void resend(String email) {
        LoginIdentifiers.normalizeEmail(email)
                .flatMap(repository::issueForResend)
                .ifPresent(delivery -> enqueue(delivery.email(), delivery.shardNo(), delivery.token().value()));
    }

    private void enqueue(String email, int shardNo, String token) {
        try {
            mailExecutor.execute(() -> mail.send(email, shardNo, token));
        } catch (TaskRejectedException rejected) {
            // Never fall back to SMTP on the request thread; the committed account can use resend.
            log.warn("Activation email delivery was not queued; the provider can request a resend");
        }
    }
}
