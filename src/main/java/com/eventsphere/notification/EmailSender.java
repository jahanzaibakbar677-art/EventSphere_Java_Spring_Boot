package com.eventsphere.notification;

/** Outbound e-mail abstraction. Swap the implementation for SMTP or a provider in production. */
public interface EmailSender {

    void send(String to, String subject, String body);
}
