package com.eventsphere.unit;

import com.eventsphere.security.TicketTokenService;
import com.eventsphere.support.TestProperties;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketTokenServiceTest {

    private final TicketTokenService service = new TicketTokenService(TestProperties.defaults());

    @Test
    void tokenRoundTripsToTicketId() {
        UUID id = UUID.randomUUID();
        assertEquals(Optional.of(id), service.verify(service.createToken(id)));
    }

    @Test
    void tokensAreDeterministicPerTicketAndDifferBetweenTickets() {
        UUID id = UUID.randomUUID();
        assertEquals(service.createToken(id), service.createToken(id));
        assertNotEquals(service.createToken(id), service.createToken(UUID.randomUUID()));
    }

    @Test
    void forgedSignatureIsRejected() {
        UUID victim = UUID.randomUUID();
        String token = service.createToken(UUID.randomUUID());
        String forged = service.createToken(victim).split("\\.")[0] + "." + token.split("\\.")[1];
        assertTrue(service.verify(forged).isEmpty());
    }

    @Test
    void malformedTokensAreRejected() {
        assertTrue(service.verify(null).isEmpty());
        assertTrue(service.verify("").isEmpty());
        assertTrue(service.verify("no-dot").isEmpty());
        assertTrue(service.verify("a.b.c").isEmpty());
        assertTrue(service.verify("!!!.???").isEmpty());
    }

    @Test
    void tokenFromAnotherSecretIsRejected() {
        TicketTokenService other = new TicketTokenService(
                TestProperties.withSecrets(TestProperties.JWT_SECRET, TestProperties.JWT_SECRET));
        assertTrue(service.verify(other.createToken(UUID.randomUUID())).isEmpty());
    }
}
