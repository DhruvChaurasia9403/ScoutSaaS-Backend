package com.veloraa.admin.internal;

import com.veloraa.admin.api.AdminFacade;
import com.veloraa.admin.api.AdminMemberView;
import com.veloraa.admin.api.AdminOrgDetailView;
import com.veloraa.admin.api.AdminOrgRow;
import com.veloraa.admin.api.PlatformStatsView;
import com.veloraa.admin.api.AdminGeoView;
import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.org.api.OrgAdminView;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMemberView;
import com.veloraa.org.api.OrgRole;
import com.veloraa.org.api.OrganizationView;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.SubscriptionFacade;
import com.veloraa.support.api.SupportFacade;
import com.veloraa.support.api.TicketStatus;
import com.veloraa.support.api.TicketView;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Composes the operator console from org/user/credit/analytics facades — no direct table access. */
@Service
class AdminService implements AdminFacade {

    /** Safety cap on rows returned to the console (and per-row enrichment work). */
    private static final int MAX_ROWS = 200;

    private final OrgFacade orgs;
    private final UserDirectoryFacade users;
    private final CreditFacade credit;
    private final AnalyticsFacade analytics;
    private final NotificationFacade notifications;
    private final DiscoveryFacade discovery;
    private final SupportFacade support;
    private final SubscriptionFacade subscriptions;
    private final AlertFacade alerts;

    AdminService(OrgFacade orgs, UserDirectoryFacade users, CreditFacade credit, AnalyticsFacade analytics,
                 NotificationFacade notifications, DiscoveryFacade discovery, SupportFacade support,
                 SubscriptionFacade subscriptions, AlertFacade alerts) {
        this.orgs = orgs;
        this.users = users;
        this.credit = credit;
        this.analytics = analytics;
        this.notifications = notifications;
        this.discovery = discovery;
        this.support = support;
        this.subscriptions = subscriptions;
        this.alerts = alerts;
    }

    @Override
    public PlatformStatsView platformStats() {
        CreditFacade.PlatformCreditStats creditStats = credit.platformCreditStats();
        return new PlatformStatsView(
                orgs.listAllOrganizations().size(),
                users.userCount(),
                discovery.totalBusinesses(),
                creditStats.purchased(),
                creditStats.consumed(),
                creditStats.outstanding());
    }

    @Override
    public List<AdminOrgRow> listOrgs(String query) {
        List<OrgAdminView> all = orgs.listAllOrganizations();
        // Resolve owner emails in one batch (so we can also match the query against them),
        // then filter + cap BEFORE the per-org enrichment (credit balance + plan) so those
        // O(N) facade calls only run for the rows we actually return.
        Map<UUID, String> ownerEmails = users.emailsByIds(all.stream().map(OrgAdminView::ownerId).toList());
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        return all.stream()
                .filter(org -> {
                    if (q.isEmpty()) {
                        return true;
                    }
                    String name = org.name() == null ? "" : org.name().toLowerCase(Locale.ROOT);
                    String email = ownerEmails.getOrDefault(org.ownerId(), "").toLowerCase(Locale.ROOT);
                    return name.contains(q) || email.contains(q);
                })
                .limit(MAX_ROWS)
                .map(org -> new AdminOrgRow(org.id(), org.name(), org.personal(),
                        ownerEmails.getOrDefault(org.ownerId(), "—"), org.memberCount(),
                        org.createdAt(), credit.balance(org.id()), subscriptions.planCodeOf(org.id())))
                .toList();
    }

    @Override
    public AdminOrgDetailView orgDetail(UUID organizationId) {
        OrganizationView org = orgs.getOrganization(organizationId)
                .orElseThrow(() -> AppException.notFound("Organization not found: " + organizationId));
        List<OrgMemberView> members = orgs.membersOf(organizationId);
        Map<UUID, String> emails = users.emailsByIds(members.stream().map(OrgMemberView::userId).toList());

        List<AdminMemberView> memberViews = members.stream()
                .map(m -> new AdminMemberView(m.userId(), emails.getOrDefault(m.userId(), "—"), m.role()))
                .toList();
        String ownerEmail = members.stream()
                .filter(m -> m.role() == OrgRole.OWNER)
                .findFirst()
                .map(m -> emails.getOrDefault(m.userId(), "—"))
                .orElse("—");

        return new AdminOrgDetailView(org.id(), org.name(), org.personal(), ownerEmail,
                credit.balance(organizationId), subscriptions.planCodeOf(organizationId),
                memberViews, analytics.dashboard(organizationId));
    }

    @Override
    public int broadcast(String subject, String message, UUID actorUserId) {
        if (message == null || message.isBlank()) {
            throw AppException.validation("Broadcast message cannot be empty.");
        }
        List<UserDirectoryFacade.UserContact> contacts = users.allContacts();
        // Fan the (blocking, per-recipient) sends out off the request thread so the API returns
        // immediately; each sendBroadcast is best-effort and never throws. UserContact is a
        // detached record, so it's safe to use off-thread.
        CompletableFuture.runAsync(() -> contacts.forEach(
                c -> notifications.sendBroadcast(c.email(), c.name(), subject, message)));
        return contacts.size();
    }

    @Override
    public AdminGeoView geoActivity() {
        return new AdminGeoView(discovery.leadGeoDistribution(300), users.userGeoDistribution(300));
    }

    @Override
    public List<TicketView> listTickets(TicketStatus status, int page, int size) {
        return support.listAll(status, page, size);
    }

    @Override
    public Map<TicketStatus, Long> ticketCounts() {
        return support.statusCounts();
    }

    @Override
    public TicketView updateTicketStatus(UUID ticketId, TicketStatus status) {
        return support.updateStatus(ticketId, status);
    }

    @Override
    public void adjustCredits(UUID organizationId, int amount, String reason, UUID actorUserId) {
        credit.adminAdjust(organizationId, amount, reason, actorUserId);
        // Notify the org owner when credits are ADDED (e.g. an operator top-up / gifting a friend).
        if (amount > 0) {
            orgs.membersOf(organizationId).stream()
                    .filter(member -> member.role() == OrgRole.OWNER)
                    .findFirst()
                    .map(OrgMemberView::userId)
                    .ifPresent(ownerId -> {
                        alerts.toUser(ownerId, organizationId, AlertCategory.BILLING, AlertSeverity.SUCCESS,
                                "CREDITS_GRANTED", amount + " credits added",
                                reason == null || reason.isBlank() ? "Credits were added to your workspace." : reason, null);
                        users.findContact(ownerId).ifPresent(owner ->
                                notifications.sendCreditsGranted(owner.email(), owner.name(), amount, reason));
                    });
        }
    }
}
