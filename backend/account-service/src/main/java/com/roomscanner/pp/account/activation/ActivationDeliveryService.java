package com.roomscanner.pp.account.activation;

import com.roomscanner.pp.account.identity.LoginIdentifiers;
import com.roomscanner.pp.account.registration.RegistrationService.PendingRegistration;
import org.springframework.stereotype.Service;

@Service
public class ActivationDeliveryService {

    private final ActivationRepository repository;
    private final ActivationMail mail;

    ActivationDeliveryService(ActivationRepository repository, ActivationMail mail) {
        this.repository = repository;
        this.mail = mail;
    }

    /** Sends the initial link after registration has committed. A failed send can be recovered by resend. */
    public void deliver(PendingRegistration pending) {
        mail.send(pending.email(), pending.shardNo(), pending.activationToken());
    }

    /** Sends only to the stored address of a pending account; callers do not get a delivery or existence result. */
    public void resend(String email) {
        LoginIdentifiers.normalizeEmail(email)
                .flatMap(repository::issueForResend)
                .ifPresent(delivery -> mail.send(delivery.email(), delivery.shardNo(), delivery.token().value()));
    }
}
