package com.veloraa.mail.api;

import java.util.List;

/**
 * Platform transactional emails, sent from the company address. Other modules call
 * these at lifecycle points (signup, verification, password reset, credit grant,
 * payment). All methods are best-effort and never throw — a mail failure must not
 * break the flow that triggered it.
 */
public interface NotificationFacade {

    /** Sent once, when a user's account becomes active (mentions starter credits). */
    void sendWelcome(String toEmail, String toName);

    /** "Confirm your email" — link carries the raw verification token. */
    void sendEmailVerification(String toEmail, String toName, String rawToken);

    /** "Reset your password" — link carries the raw reset token. */
    void sendPasswordReset(String toEmail, String toName, String rawToken);

    /** "You've received N credits" (e.g. an admin/operator top-up). */
    void sendCreditsGranted(String toEmail, String toName, int amount, String reason);

    /** Payment receipt after a successful purchase. */
    void sendPaymentReceipt(String toEmail, String toName, Receipt receipt);

    /** Alert the operator(s) that a user raised a support ticket. */
    void sendTicketRaised(List<String> toEmails, String fromEmail, String subject, String description, String pageUrl);

    /** Tell a user they earned referral credits. */
    void sendReferralReward(String toEmail, String toName, int credits);

    /** Tell a user their bulk auto-send finished. */
    void sendBulkComplete(String toEmail, String toName, int sent, int skipped, int failed);

    /** Invite someone to join an organization — link carries the raw invite token. */
    void sendTeamInvite(String toEmail, String inviterName, String orgName, String rawToken);

    /**
     * Remind a user that their plan renews soon (a few days out): their monthly credit
     * allowance resets, and unused credits don't roll over.
     */
    void sendRenewalReminder(String toEmail, String toName, String planName, int daysLeft,
                             String renewsOn, int creditsLeft);

    /** Operator broadcast/announcement to one recipient (the admin console fans this out to all users). */
    void sendBroadcast(String toEmail, String toName, String subject, String message);

    /** Receipt line items resolved by the billing module. */
    record Receipt(String packCode, int credits, long amountMinor, String currency, String paymentId) {
    }
}
