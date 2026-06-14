package com.veloraa.admin.api;

import com.veloraa.support.api.TicketStatus;
import com.veloraa.support.api.TicketView;

import java.util.List;
import java.util.UUID;

/**
 * Platform-operator capabilities: inspect orgs/users and adjust credits. Callers
 * must already be platform ADMIN (enforced at the controller).
 */
public interface AdminFacade {

    PlatformStatsView platformStats();

    List<AdminOrgRow> listOrgs();

    AdminOrgDetailView orgDetail(UUID organizationId);

    /** Grant (positive) or deduct (negative) credits for an org, with an audited reason. */
    void adjustCredits(UUID organizationId, int amount, String reason, UUID actorUserId);

    /** Platform-wide geographic activity (discovered businesses + approximate user locations) for the globe. */
    AdminGeoView geoActivity();

    /** All support tickets, newest first. */
    List<TicketView> listTickets();

    /** Triage a support ticket. */
    TicketView updateTicketStatus(UUID ticketId, TicketStatus status);
}
