package com.veloraa.inbox.internal;

import com.veloraa.inbox.api.ContactPolicyFacade;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Cross-org contact governor. The {@code leads} pool is shared, so without this a
 * single business could be emailed by every user. Two rules, both tunable via
 * {@link ContactPolicyProperties}:
 *
 * <ul>
 *   <li><b>Cooldown</b> — a DIFFERENT org can't contact a lead within
 *       {@code cooldownDays} of the platform's last contact.</li>
 *   <li><b>Distinct-sender cap</b> — at most {@code maxDistinctOrgs} different orgs
 *       may contact one lead within {@code windowDays}.</li>
 * </ul>
 *
 * The same org is never blocked from its own follow-up (its per-account daily cap
 * governs that). Enforced only at send time; drafting stays free.
 */
@Service
class ContactPolicyService implements ContactPolicyFacade {

    private final LeadContactRepository contacts;
    private final ContactPolicyProperties properties;

    ContactPolicyService(LeadContactRepository contacts, ContactPolicyProperties properties) {
        this.contacts = contacts;
        this.properties = properties;
    }

    @Override
    @Transactional(readOnly = true)
    public ContactStatus statusFor(UUID leadId, UUID organizationId) {
        List<LeadContact> rows = contacts.findByLeadId(leadId);
        if (rows.isEmpty()) {
            return new ContactStatus(false, null, null, null);
        }
        Instant lastByAnyone = rows.stream()
                .map(LeadContact::getLastContactedAt).max(Comparator.naturalOrder()).orElse(null);
        Instant now = Instant.now();

        // Cooldown: the most recent contact by ANY OTHER org, if within the window.
        Instant cooldownCutoff = now.minus(properties.getCooldownDays(), ChronoUnit.DAYS);
        Instant blockingOther = rows.stream()
                .filter(r -> !r.getOrganizationId().equals(organizationId))
                .map(LeadContact::getLastContactedAt)
                .filter(t -> t.isAfter(cooldownCutoff))
                .max(Comparator.naturalOrder())
                .orElse(null);
        if (blockingOther != null) {
            Instant retryAfter = blockingOther.plus(properties.getCooldownDays(), ChronoUnit.DAYS);
            return new ContactStatus(true, cooldownReason(retryAfter), retryAfter, lastByAnyone);
        }

        // Distinct-sender cap within the rolling window.
        Instant windowCutoff = now.minus(properties.getWindowDays(), ChronoUnit.DAYS);
        Set<UUID> distinctRecent = rows.stream()
                .filter(r -> r.getLastContactedAt().isAfter(windowCutoff))
                .map(LeadContact::getOrganizationId)
                .collect(Collectors.toSet());
        if (!distinctRecent.contains(organizationId) && distinctRecent.size() >= properties.getMaxDistinctOrgs()) {
            return new ContactStatus(true, capReason(), null, lastByAnyone);
        }

        return new ContactStatus(false, null, null, lastByAnyone);
    }

    @Override
    public void assertCanContact(UUID leadId, UUID organizationId) {
        ContactStatus status = statusFor(leadId, organizationId);
        if (status.blocked()) {
            throw AppException.conflict(status.reason());
        }
    }

    @Override
    @Transactional
    public void recordContact(UUID leadId, UUID organizationId) {
        LeadContact row = contacts.findByLeadIdAndOrganizationId(leadId, organizationId)
                .orElseGet(() -> new LeadContact(leadId, organizationId));
        row.recordSend();
        contacts.save(row);
    }

    private static String cooldownReason(Instant retryAfter) {
        return "This business was recently contacted through the platform. To protect their inbox, "
                + "you can reach out again on or after " + retryAfter.atZone(ZoneOffset.UTC).toLocalDate() + ".";
    }

    private static String capReason() {
        return "This business has recently been contacted by several users. To protect their inbox, "
                + "new outreach is paused for now. Try again later or pick a different lead.";
    }
}
