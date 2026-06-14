package com.veloraa.mail.internal;

/**
 * Low-level transport for a single platform email. Implementations are best-effort:
 * a delivery failure is logged, never thrown, so a transactional email can never
 * break the business flow that triggered it (signup, login, purchase, ...).
 */
interface PlatformMailer {

    /** Send one HTML email. Returns true if it was handed to the provider. */
    boolean send(String toEmail, String toName, String subject, String html);
}
