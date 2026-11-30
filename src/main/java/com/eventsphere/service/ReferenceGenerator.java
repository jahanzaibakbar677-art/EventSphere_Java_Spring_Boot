package com.eventsphere.service;

import java.security.SecureRandom;

/** Human-friendly, unguessable references (no ambiguous characters such as 0/O or 1/I). */
public final class ReferenceGenerator {

    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private ReferenceGenerator() {
    }

    public static String booking() {
        return "BK-" + random(10);
    }

    public static String payment() {
        return "PAY-" + random(14);
    }

    public static String ticket() {
        return "TKT-" + random(12);
    }

    static String random(int length) {
        char[] chars = new char[length];
        for (int i = 0; i < length; i++) {
            chars[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
        }
        return new String(chars);
    }
}
