package com.veloraa.mail.api;

/**
 * Operator kill-switch for OUTBOUND PLATFORM EMAIL (welcome / verification / renewal / broadcast /
 * bulk-complete, etc.). When paused, the platform mailer becomes a no-op — but the in-app
 * notification center keeps recording everything, so nothing is lost and the bell stays useful.
 *
 * <p>Does NOT affect a user's own Gmail outreach to businesses (that's the product's core function,
 * sent via the user's connected account, not this mailer).
 */
public interface MailControlFacade {

    /** True if outbound platform email is currently paused. */
    boolean emailsPaused();

    /** Pause or resume outbound platform email (admin only). */
    void setEmailsPaused(boolean paused);
}
