package com.eventsphere.security;

import com.eventsphere.config.AppProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Creates and verifies ticket verification tokens of the form {@code base64url(ticketId).base64url(hmac)}.
 * <p>
 * The token is an HMAC-SHA256 signature over the ticket id, so it cannot be forged or guessed, nothing
 * secret is stored in the database, and the token can be re-derived whenever the customer opens the
 * ticket. Whether the ticket is still admissible is always decided by its database status.
 */
@Service
public class TicketTokenService {

    private static final String ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final SecretKeySpec key;

    public TicketTokenService(AppProperties properties) {
        byte[] secret = JwtService.SecretKeys.decode(properties.security().ticketTokenSecret(),
                "eventsphere.security.ticket-token-secret (TICKET_TOKEN_SECRET)");
        this.key = new SecretKeySpec(secret, ALGORITHM);
    }

    public String createToken(UUID ticketId) {
        byte[] id = toBytes(ticketId);
        return ENCODER.encodeToString(id) + "." + ENCODER.encodeToString(sign(id));
    }

    /** @return the ticket id if the token is well formed and its signature is valid */
    public Optional<UUID> verify(String token) {
        if (token == null) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot != token.lastIndexOf('.') || token.length() > 200) {
            return Optional.empty();
        }
        try {
            byte[] id = DECODER.decode(token.substring(0, dot));
            byte[] signature = DECODER.decode(token.substring(dot + 1));
            if (id.length != 16) {
                return Optional.empty();
            }
            // constant-time comparison prevents timing attacks on the signature
            if (!MessageDigest.isEqual(sign(id), signature)) {
                return Optional.empty();
            }
            ByteBuffer buffer = ByteBuffer.wrap(id);
            return Optional.of(new UUID(buffer.getLong(), buffer.getLong()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private byte[] sign(byte[] data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC not available", e);
        }
    }

    private static byte[] toBytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }
}
