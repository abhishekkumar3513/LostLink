package com.lostlink.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class AccountMail {
    record Link(String email, boolean verify, String token) {}
    private static final Logger log = LoggerFactory.getLogger(AccountMail.class);
    private final JavaMailSender sender;
    private final String origin;

    AccountMail(JavaMailSender sender, @Value("${lostlink.origin}") String origin) {
        this.sender = sender;
        this.origin = origin;
    }

    @TransactionalEventListener
    void send(Link event) {
        var mail = new SimpleMailMessage();
        mail.setFrom("LostLink <accounts@lostlink.test>");
        mail.setTo(event.email());
        mail.setSubject(event.verify() ? "Verify your LostLink email" : "Reset your LostLink password");
        String path = event.verify() ? "/verify" : "/reset";
        String lifetime = event.verify() ? "24 hours" : "20 minutes";
        mail.setText(mail.getSubject() + "\n\n" + origin + path + "#" + event.token()
                + "\n\nThis single-use link expires in " + lifetime
                + ". If you did not request this, ignore this message.");
        try {
            sender.send(mail);
        } catch (MailException failure) {
            // Never log mail contents, link tokens or recipients.
            log.warn("Account mail delivery failed. A new link can be requested. {}",
                    failure.getClass().getSimpleName());
        }
    }
}
