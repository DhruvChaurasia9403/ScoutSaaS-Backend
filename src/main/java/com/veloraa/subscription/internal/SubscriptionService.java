package com.veloraa.subscription.internal;

import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.Plan;
import com.veloraa.subscription.api.PlanView;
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

@Service
class SubscriptionService implements SubscriptionFacade {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);
    private static final long PERIOD_DAYS = 30;

    private final SubscriptionRepository subscriptions;
    private final CreditFacade credit;

    /** When false, every feature is entitled — lets tests exercise send/follow-up flows without a paid plan. */
    @Value("${veloraa.subscription.enforce-gates:true}")
    private boolean enforceGates;

    SubscriptionService(SubscriptionRepository subscriptions, CreditFacade credit) {
        this.subscriptions = subscriptions;
        this.credit = credit;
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
    @Transactional
    public SubscriptionView view(UUID organizationId) {
        Subscription sub = ensure(organizationId);
        Plan p = Plan.fromCode(sub.getPlanCode());
        return new SubscriptionView(p.name(), p.displayName(), p.monthlyCredits(), p.seats(),
                sub.getCurrentPeriodEnd(), featureNames(p));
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
    public void assignPlan(UUID organizationId, String planCode, UUID actorUserId) {
        Plan target = Plan.fromCode(planCode);
        Subscription sub = ensure(organizationId);
        Instant now = Instant.now();
        sub.setPlanCode(target.name());
        sub.setPeriod(now, now.plus(PERIOD_DAYS, ChronoUnit.DAYS));
        grantAllowance(sub, target);
        log.info("Org {} assigned plan {} by {}", organizationId, target.name(), actorUserId);
    }

    @Override
    public List<PlanView> listPlans() {
        return java.util.Arrays.stream(Plan.values())
                .map(p -> new PlanView(p.name(), p.displayName(), p.monthlyPriceUsdCents(),
                        p.monthlyCredits(), p.dailyAiCap(), p.seats(), featureNames(p)))
                .toList();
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
        if (plan.monthlyCredits() <= 0) {
            return;
        }
        String key = "sub:" + sub.getOrganizationId() + ":" + plan.name() + ":" + sub.getCurrentPeriodStart().getEpochSecond();
        credit.grant(sub.getOrganizationId(), plan.monthlyCredits(), CreditSource.SUBSCRIPTION, null,
                sub.getCurrentPeriodEnd(), key);
    }

    private static List<String> featureNames(Plan plan) {
        return plan.features().stream().map(Enum::name).toList();
    }
}
