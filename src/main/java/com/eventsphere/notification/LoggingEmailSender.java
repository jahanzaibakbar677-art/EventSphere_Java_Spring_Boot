package com.eventsphere.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Development e-mail transport: logs the message instead of sending it (no paid service needed). */
@Component
public class LoggingEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger("eventsphere.mail");

    @Override
    public void send(String to, String subject, String body) {
        log.info("[dev-mail] to={} subject=\"{}\" body=\"{}\"", maskEmail(to), subject, body);
    }

    static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? email.substring(at) : "");
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
