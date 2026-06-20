package com.veloraa.subscription.internal;

import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMemberView;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.OfferView;
import com.veloraa.subscription.api.Plan;
import com.veloraa.subscription.api.PlanView;
import com.veloraa.subscription.api.PricingView;
import com.veloraa.subscription.api.SubscriptionFacade;
import com.veloraa.subscription.api.SubscriptionView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
class SubscriptionService implements SubscriptionFacade {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);
    private static final long PERIOD_DAYS = 30;

    /** How many days before a period ends we send the "renews soon" reminder. */
    private static final long REMINDER_LEAD_DAYS = 3;

    private final SubscriptionRepository subscriptions;
    private final CreditFacade credit;
    private final PlanConfigRepository planConfigs;
    private final OfferRepository offers;
    private final UserDirectoryFacade users;
    private final NotificationFacade notifications;
    private final OrgFacade orgs;
    private final AlertFacade alerts;

    /** When false, every feature is entitled — lets tests exercise send/follow-up flows without a paid plan. */
    @Value("${veloraa.subscription.enforce-gates:true}")
    private boolean enforceGates;

    SubscriptionService(SubscriptionRepository subscriptions, CreditFacade credit,
                        PlanConfigRepository planConfigs, OfferRepository offers,
                        UserDirectoryFacade users, NotificationFacade notifications, OrgFacade orgs,
                        AlertFacade alerts) {
        this.subscriptions = subscriptions;
        this.credit = credit;
        this.planConfigs = planConfigs;
        this.offers = offers;
        this.users = users;
        this.notifications = notifications;
        this.orgs = orgs;
        this.alerts = alerts;
    }

    // ── effective price/credits (admin override or enum default) ──────────────────
    private int effectiveCredits(Plan plan) {
        return planConfigs.findById(plan.name()).map(PlanConfig::getMonthlyCredits).orElse(plan.monthlyCredits());
    }

    private int effectivePriceCents(Plan plan) {
        return planConfigs.findById(plan.name()).map(PlanConfig::getPriceUsdCents).orElse(plan.monthlyPriceUsdCents());
    }

    /** Find the org's subscription, lazily creating a FREE one (no grant — the signup bonus covers month 1). */
    @Transactional
    Subscription ensure(UUID organizationId) {
        return subscriptions.findByOrganizationId(organizationId).orElseGet(() -> {
            Instant now = Instant.now();
            try {
                return subscriptions.save(new Subscription(
                        organizationId, Plan.FREE.name(), now, now.plus(PERIOD_DAYS, ChronoUnit.DAYS)));
            } catch (DataIntegrityViolationException race) {
                // Concurrent first-access created it — re-read.
                return subscriptions.findByOrganizationId(organizationId).orElseThrow(() -> race);
            }
        });
    }

    @Override
    @Transactional
    public Plan plan(UUID organizationId) {
        return Plan.fromCode(ensure(organizationId).getPlanCode());
    }

    @Override
    @Transactional(readOnly = true)
    public String planCodeOf(UUID organizationId) {
        return subscriptions.findByOrganizationId(organizationId)
                .map(Subscription::getPlanCode)
                .orElse(Plan.FREE.name());
    }

    @Override
    @Transactional
    public SubscriptionView view(UUID organizationId) {
        Subscription sub = ensure(organizationId);
        Plan p = Plan.fromCode(sub.getPlanCode());
        return new SubscriptionView(p.name(), p.displayName(), effectiveCredits(p), p.seats(),
                p.maxRoster(), sub.getCurrentPeriodEnd(), featureNames(p));
    }

    @Override
    @Transactional
    public boolean entitled(UUID organizationId, Feature feature) {
        if (!enforceGates) {
            return true; // gates disabled (tests / staging)
        }
        return plan(organizationId).has(feature);
    }

    @Override
    @Transactional
    public int seats(UUID organizationId) {
        return plan(organizationId).seats();
    }

    @Override
    @Transactional
    public int dailyAiCap(UUID organizationId) {
        return plan(organizationId).dailyAiCap();
    }

    @Override
    @Transactional
    public int maxRoster(UUID organizationId) {
        return plan(organizationId).maxRoster();
    }

    @Override
    @Transactional
    public void assignPlan(UUID organizationId, String planCode, UUID actorUserId) {
        Plan target = Plan.fromCode(planCode);
        Subscription sub = ensure(organizationId);
        Instant now = Instant.now();
        sub.setPlanCode(target.name());
        sub.setPeriod(now, now.plus(PERIOD_DAYS, ChronoUnit.DAYS));
        grantAllowance(sub, target);
        log.info("Org {} assigned plan {} by {}", organizationId, target.name(), actorUserId);
        alerts.toOrgMembers(organizationId, null, AlertCategory.ACCOUNT, AlertSeverity.SUCCESS, "PLAN_CHANGED",
                "You're now on " + target.displayName(),
                "Your workspace plan is " + target.displayName() + " — " + target.monthlyCredits()
                        + " credits/month.", "/settings");
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlanView> listPlans() {
        return java.util.Arrays.stream(Plan.values())
                .map(p -> new PlanView(p.name(), p.displayName(), effectivePriceCents(p),
                        effectiveCredits(p), p.dailyAiCap(), p.seats(), featureNames(p)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PricingView pricing() {
        return new PricingView(listPlans(), activeOffer().orElse(null));
    }

    private java.util.Optional<OfferView> activeOffer() {
        Instant now = Instant.now();
        return offers.findFirstByStartsAtLessThanEqualAndEndsAtGreaterThanEqualOrderByPercentOffDesc(now, now)
                .map(this::toOfferView);
    }

    @Override
    @Transactional
    public void updatePlanConfig(String planCode, int priceUsdCents, int monthlyCredits, UUID actorUserId) {
        Plan plan = Plan.fromCode(planCode); // validates the code
        if (priceUsdCents < 0 || monthlyCredits < 0) {
            throw AppException.validation("Price and credits must be non-negative.");
        }
        planConfigs.findById(plan.name())
                .ifPresentOrElse(
                        cfg -> cfg.update(priceUsdCents, monthlyCredits),
                        () -> planConfigs.save(new PlanConfig(plan.name(), priceUsdCents, monthlyCredits)));
        log.info("Plan {} reconfigured (price {}c, {} credits) by {}", plan.name(), priceUsdCents, monthlyCredits, actorUserId);
    }

    @Override
    @Transactional
    public OfferView scheduleOffer(int percentOff, String label, Instant startsAt, Instant endsAt, UUID actorUserId) {
        if (percentOff < 1 || percentOff > 90) {
            throw AppException.validation("Offer percent must be between 1 and 90.");
        }
        if (startsAt == null || endsAt == null || !endsAt.isAfter(startsAt)) {
            throw AppException.validation("Offer end must be after its start.");
        }
        Offer offer = offers.save(new Offer(percentOff, label, startsAt, endsAt));
        log.info("Offer scheduled: {}% {}–{} by {}", percentOff, startsAt, endsAt, actorUserId);
        return toOfferView(offer);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OfferView> listOffers() {
        return offers.findAllByOrderByStartsAtDesc().stream().map(this::toOfferView).toList();
    }

    @Override
    @Transactional
    public void cancelOffer(UUID offerId, UUID actorUserId) {
        offers.deleteById(offerId);
        log.info("Offer {} cancelled by {}", offerId, actorUserId);
    }

    /** Announce offers that have started but not yet been emailed out (called by the scheduler). */
    @Transactional
    public void notifyStartedOffers() {
        Instant now = Instant.now();
        for (Offer offer : offers.findByNotifiedFalseAndStartsAtLessThanEqual(now)) {
            offer.markNotified();
            if (offer.getEndsAt().isBefore(now)) {
                continue; // already ended before we got to it — mark done, don't spam
            }
            String label = (offer.getLabel() == null || offer.getLabel().isBlank()) ? "Limited-time offer" : offer.getLabel();
            String subject = offer.getPercentOff() + "% off ScoutSaaS — limited time";
            String message = label + ": " + offer.getPercentOff() + "% off all ScoutSaaS plans, through "
                    + offer.getEndsAt().toString().substring(0, 10) + ". Upgrade now to lock in the lower price.";
            // Fan out off-thread; each send is best-effort and never throws.
            var contacts = users.allContacts();
            CompletableFuture.runAsync(() -> contacts.forEach(
                    c -> notifications.sendBroadcast(c.email(), c.name(), subject, message)));
            log.info("Announced offer {}% to {} users", offer.getPercentOff(), contacts.size());
        }
    }

    private OfferView toOfferView(Offer o) {
        Instant now = Instant.now();
        boolean active = !o.getStartsAt().isAfter(now) && !o.getEndsAt().isBefore(now);
        return new OfferView(o.getId().toString(), o.getPercentOff(), o.getLabel(),
                o.getStartsAt(), o.getEndsAt(), active);
    }

    /**
     * Daily sweep: email each org's owner once, ~3 days before its period ends, that the plan
     * renews soon and unused credits reset. Idempotent per period via {@code renewalReminded}.
     */
    @Transactional
    public int remindExpiringSoon() {
        Instant now = Instant.now();
        Instant windowEnd = now.plus(REMINDER_LEAD_DAYS, ChronoUnit.DAYS);
        List<Subscription> soon = subscriptions.findByRenewalRemindedFalseAndCurrentPeriodEndBetween(now, windowEnd);
        for (Subscription sub : soon) {
            sub.markRenewalReminded(); // mark first so a transient mail failure can't re-spam
            Plan plan = Plan.fromCode(sub.getPlanCode());
            int balance = credit.balance(sub.getOrganizationId());
            int daysLeft = (int) Math.max(1, ChronoUnit.DAYS.between(now, sub.getCurrentPeriodEnd()));
            String renewsOn = sub.getCurrentPeriodEnd().toString().substring(0, 10);
            orgs.membersOf(sub.getOrganizationId()).stream()
                    .filter(member -> member.role() == OrgRole.OWNER)
                    .findFirst()
                    .map(OrgMemberView::userId)
                    .ifPresent(ownerId -> {
                        alerts.toUser(ownerId, sub.getOrganizationId(), AlertCategory.BILLING, AlertSeverity.WARNING,
                                "RENEWAL_REMINDER", "Your plan renews in " + daysLeft + " day" + (daysLeft == 1 ? "" : "s"),
                                plan.displayName() + " renews on " + renewsOn + "; unused credits reset then.", "/settings");
                        users.findContact(ownerId).ifPresent(owner -> notifications.sendRenewalReminder(
                                owner.email(), owner.name(), plan.displayName(), daysLeft, renewsOn, balance));
                    });
        }
        if (!soon.isEmpty()) {
            log.info("Sent {} renewal reminder(s)", soon.size());
        }
        return soon.size();
    }

    /** Renewal sweep: roll any ended period forward and grant the next allowance. Idempotent per period. */
    @Transactional
    public int renewDue() {
        List<Subscription> due = subscriptions.findByCurrentPeriodEndBefore(Instant.now());
        for (Subscription sub : due) {
            sub.setPeriod(sub.getCurrentPeriodEnd(), sub.getCurrentPeriodEnd().plus(PERIOD_DAYS, ChronoUnit.DAYS));
            grantAllowance(sub, Plan.fromCode(sub.getPlanCode()));
        }
        if (!due.isEmpty()) {
            log.info("Renewed {} subscription period(s)", due.size());
        }
        return due.size();
    }

    /** Grant the plan's monthly credits for the subscription's current period (idempotent, expires at period end). */
    private void grantAllowance(Subscription sub, Plan plan) {
        int credits = effectiveCredits(plan);
        if (credits <= 0) {
            return;
        }
        String key = "sub:" + sub.getOrganizationId() + ":" + plan.name() + ":" + sub.getCurrentPeriodStart().getEpochSecond();
        credit.grant(sub.getOrganizationId(), credits, CreditSource.SUBSCRIPTION, null,
                sub.getCurrentPeriodEnd(), key);
    }

    private static List<String> featureNames(Plan plan) {
        return plan.features().stream().map(Enum::name).toList();
    }
}
