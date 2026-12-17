package com.roomscanner.pp.account.activation;

import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class ActivationMail {

    private static final Logger log = LoggerFactory.getLogger(ActivationMail.class);

    private final JavaMailSender sender;
    private final String from;
    private final URI page;

    ActivationMail(JavaMailSender sender, @Value("${pp.activation.mail-from}") String from,
            @Value("${pp.activation.frontend-origin}") URI origin) {
        this.sender = sender;
        this.from = from;
        if ((!"https".equals(origin.getScheme()) && !"http".equals(origin.getScheme())) || origin.getHost() == null
                || origin.getUserInfo() != null || origin.getRawQuery() != null || origin.getRawFragment() != null
                || (!origin.getPath().isEmpty() && !"/".equals(origin.getPath()))) {
            throw new IllegalArgumentException("pp.activation.frontend-origin must be an HTTP(S) origin");
        }
        this.page = origin.resolve("/auth/activate");
    }

    void send(String email, int shardNo, String token) {
        // A fragment keeps the credential out of frontend web-server access logs and link previews.
        String link = page + "#shard=" + shardNo + "&token=" + token;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Activate your RoomScanner provider account");
        message.setText("Open the link below to activate your RoomScanner provider account.\n\n"
                + link + "\n\nThe link expires after 24 hours. If you did not register, ignore this email.");
        try {
            sender.send(message);
        } catch (MailException e) {
            // Provider errors can include the recipient or message. Do not log their contents.
            log.warn("Activation email was not accepted by the mail transport ({})", e.getClass().getSimpleName());
        }
    }
}
