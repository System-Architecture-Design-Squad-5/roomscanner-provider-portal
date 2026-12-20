package com.roomscanner.pp.account.activation;

import com.roomscanner.pp.account.identity.LoginIdentifiers;
import com.roomscanner.pp.account.registration.RegistrationService.PendingRegistration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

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

    /** Queues delivery after registration has committed. A missed send can be recovered by resend. */
    public void deliver(PendingRegistration pending) {
        enqueue(pending.email(), pending.shardNo(), pending.activationToken());
    }

    /** Queues mail only for a pending account; callers do not get a delivery or existence result. */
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
