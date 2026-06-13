package com.veloraa.inbox.internal;

import com.veloraa.shared.error.AppException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Salted SHA-256 of a normalized email, for the global do-not-contact list (no plaintext at rest). */
final class EmailHash {

    private EmailHash() {
    }

    static String of(String normalizedEmail, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((salt + ":" + normalizedEmail).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception e) {
            throw AppException.upstream("Could not hash email for suppression.");
        }
    }
}
