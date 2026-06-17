package com.veloraa.admin.internal;

import com.veloraa.admin.api.AdminFacade;
import com.veloraa.admin.api.AdminMemberView;
import com.veloraa.admin.api.AdminOrgDetailView;
import com.veloraa.admin.api.AdminOrgRow;
import com.veloraa.admin.api.PlatformStatsView;
import com.veloraa.admin.api.AdminGeoView;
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
import com.veloraa.support.api.SupportFacade;
import com.veloraa.support.api.TicketStatus;
import com.veloraa.support.api.TicketView;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Composes the operator console from org/user/credit/analytics facades — no direct table access. */
@Service
class AdminService implements AdminFacade {

    private final OrgFacade orgs;
    private final UserDirectoryFacade users;
    private final CreditFacade credit;
    private final AnalyticsFacade analytics;
    private final NotificationFacade notifications;
    private final DiscoveryFacade discovery;
    private final SupportFacade support;

    AdminService(OrgFacade orgs, UserDirectoryFacade users, CreditFacade credit, AnalyticsFacade analytics,
                 NotificationFacade notifications, DiscoveryFacade discovery, SupportFacade support) {
        this.orgs = orgs;
        this.users = users;
        this.credit = credit;
        this.analytics = analytics;
        this.notifications = notifications;
        this.discovery = discovery;
        this.support = support;
    }

    @Override
    public PlatformStatsView platformStats() {
        return new PlatformStatsView(orgs.listAllOrganizations().size(), users.userCount());
    }

    @Override
    public List<AdminOrgRow> listOrgs() {
        List<OrgAdminView> all = orgs.listAllOrganizations();
        Map<UUID, String> ownerEmails = users.emailsByIds(all.stream().map(OrgAdminView::ownerId).toList());
        return all.stream()
                .map(org -> new AdminOrgRow(org.id(), org.name(), org.personal(),
                        ownerEmails.getOrDefault(org.ownerId(), "—"), org.memberCount(),
                        org.createdAt(), credit.balance(org.id())))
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
                credit.balance(organizationId), memberViews, analytics.dashboard(organizationId));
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
    public List<TicketView> listTickets() {
        return support.listAll();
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
                    .flatMap(users::findContact)
                    .ifPresent(owner -> notifications.sendCreditsGranted(
                            owner.email(), owner.name(), amount, reason));
        }
    }
}
