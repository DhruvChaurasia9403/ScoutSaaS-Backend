package com.veloraa.admin.internal;

import com.veloraa.admin.api.AdminFacade;
import com.veloraa.admin.api.AdminMemberView;
import com.veloraa.admin.api.AdminOrgDetailView;
import com.veloraa.admin.api.AdminOrgRow;
import com.veloraa.admin.api.PlatformStatsView;
import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.org.api.OrgAdminView;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMemberView;
import com.veloraa.org.api.OrgRole;
import com.veloraa.org.api.OrganizationView;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Composes the operator console from org/user/credit/analytics facades — no direct table access. */
@Service
class AdminService implements AdminFacade {

    private final OrgFacade orgs;
    private final UserDirectoryFacade users;
    private final CreditFacade credit;
    private final AnalyticsFacade analytics;

    AdminService(OrgFacade orgs, UserDirectoryFacade users, CreditFacade credit, AnalyticsFacade analytics) {
        this.orgs = orgs;
        this.users = users;
        this.credit = credit;
        this.analytics = analytics;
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
    public void adjustCredits(UUID organizationId, int amount, String reason, UUID actorUserId) {
        credit.adminAdjust(organizationId, amount, reason, actorUserId);
    }
}
