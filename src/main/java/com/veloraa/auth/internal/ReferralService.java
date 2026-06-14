package com.veloraa.auth.internal;

import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMembershipView;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.tx.AfterCommit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Share-for-credits referrals. A new user applies a referral code shortly after
 * signing up: the referrer earns {@link #REFERRER_REWARD} credits (capped at
 * {@link #DAILY_CAP}/day), the new user gets {@link #REFERRED_BONUS}. One reward per
 * referred user; self-referral and stale accounts are rejected. Credit grants are
 * idempotency-keyed so a retried claim can't double-pay.
 */
@Service
public class ReferralService {

    static final int REFERRER_REWARD = 15;
    static final int REFERRED_BONUS = 10;
    static final int DAILY_CAP = 2;
    private static final Duration REWARD_WINDOW = Duration.ofHours(24);
    private static final Duration ELIGIBLE_WINDOW = Duration.ofDays(7);
    private static final Duration CREDIT_TTL = Duration.ofDays(365);
    // Unambiguous alphabet (no 0/O/1/I).
    private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    private final UserRepository users;
    private final ReferralRepository referrals;
    private final CreditFacade credits;
    private final OrgFacade orgs;
    private final NotificationFacade notifications;
    private final SecureRandom random = new SecureRandom();

    ReferralService(UserRepository users, ReferralRepository referrals, CreditFacade credits,
                    OrgFacade orgs, NotificationFacade notifications) {
        this.users = users;
        this.referrals = referrals;
        this.credits = credits;
        this.orgs = orgs;
        this.notifications = notifications;
    }

    /** Give the user a unique shareable code if they don't have one (called at provision, within its tx). */
    void ensureReferralCode(User user) {
        if (user.getReferralCode() != null && !user.getReferralCode().isBlank()) {
            return;
        }
        for (int attempt = 0; attempt < 6; attempt++) {
            String code = randomCode();
            if (users.findByReferralCode(code).isEmpty()) {
                user.setReferralCode(code);
                return;
            }
        }
        user.setReferralCode(randomCode() + Integer.toHexString(user.getId().hashCode()));
    }

    /** Apply a referral code for a just-signed-up user. Idempotent, capped, anti-self-deal. */
    @Transactional
    public ClaimResult claim(UUID userId, String rawCode) {
        User me = users.findById(userId)
                .orElseThrow(() -> AppException.unauthenticated("User not found."));
        if (referrals.existsByReferredUserId(userId)) {
            return ClaimResult.none("A referral has already been applied to this account.");
        }
        if (me.getCreatedAt() != null && me.getCreatedAt().isBefore(Instant.now().minus(ELIGIBLE_WINDOW))) {
            return ClaimResult.none("The referral window for this account has passed.");
        }
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
        if (code.isBlank()) {
            return ClaimResult.none("Enter a referral code.");
        }
        User referrer = users.findByReferralCode(code).orElse(null);
        if (referrer == null || referrer.getId().equals(userId)) {
            return ClaimResult.none("That referral code isn't valid.");
        }

        int awarded = 0;
        UUID referrerOrg = personalOrg(referrer.getId());
        long recentRewards = referrals.countByReferrerUserIdAndCreditsAwardedGreaterThanAndCreatedAtAfter(
                referrer.getId(), 0, Instant.now().minus(REWARD_WINDOW));
        if (recentRewards < DAILY_CAP && referrerOrg != null) {
            credits.grant(referrerOrg, REFERRER_REWARD, CreditSource.REFERRAL, null,
                    Instant.now().plus(CREDIT_TTL), "referral:" + userId);
            awarded = REFERRER_REWARD;
        }
        referrals.save(new Referral(referrer.getId(), userId, awarded));

        UUID myOrg = personalOrg(userId);
        if (myOrg != null) {
            credits.grant(myOrg, REFERRED_BONUS, CreditSource.REFERRAL, null,
                    Instant.now().plus(CREDIT_TTL), "referred-bonus:" + userId);
        }
        if (awarded > 0) {
            String email = referrer.getEmail();
            String name = referrer.getName();
            int finalAwarded = awarded;
            AfterCommit.run(() -> notifications.sendReferralReward(email, name, finalAwarded));
        }
        return new ClaimResult(true, REFERRED_BONUS,
                "Referral applied — " + REFERRED_BONUS + " bonus credits added to your account.");
    }

    @Transactional(readOnly = true)
    public ReferralStats stats(UUID userId) {
        User me = users.findById(userId)
                .orElseThrow(() -> AppException.unauthenticated("User not found."));
        return new ReferralStats(me.getReferralCode(),
                referrals.countByReferrerUserId(userId), referrals.sumCreditsAwarded(userId));
    }

    private UUID personalOrg(UUID userId) {
        List<OrgMembershipView> memberships = orgs.listMembershipsForUser(userId);
        return memberships.isEmpty() ? null : memberships.get(0).organizationId();
    }

    private String randomCode() {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    public record ClaimResult(boolean applied, int bonusCredits, String message) {
        static ClaimResult none(String message) {
            return new ClaimResult(false, 0, message);
        }
    }

    public record ReferralStats(String code, long referredCount, long creditsEarned) {
    }
}
