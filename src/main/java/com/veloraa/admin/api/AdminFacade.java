package com.veloraa.admin.api;

import com.veloraa.support.api.TicketStatus;
import com.veloraa.support.api.TicketView;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Platform-operator capabilities: inspect orgs/users and adjust credits. Callers
 * must already be platform ADMIN (enforced at the controller).
 */
public interface AdminFacade {

    PlatformStatsView platformStats();

    /**
     * Org list for the console, newest first, capped for safety. When {@code query} is non-blank,
     * filters to orgs whose name or owner email contains it (case-insensitive).
     */
    List<AdminOrgRow> listOrgs(String query);

    AdminOrgDetailView orgDetail(UUID organizationId);

    /** Grant (positive) or deduct (negative) credits for an org, with an audited reason. */
    void adjustCredits(UUID organizationId, int amount, String reason, UUID actorUserId);

    /** Send an operator announcement email to every registered user. Returns the recipient count. */
    int broadcast(String subject, String message, UUID actorUserId);

    /** Platform-wide geographic activity (discovered businesses + approximate user locations) for the globe. */
    AdminGeoView geoActivity();

    /** A page of support tickets, newest first; {@code status} null = all. Paginated for scale. */
    List<TicketView> listTickets(TicketStatus status, int page, int size);

    /** Ticket counts per status (for the triage-tab badges). */
    Map<TicketStatus, Long> ticketCounts();

    /** Triage a support ticket. */
    TicketView updateTicketStatus(UUID ticketId, TicketStatus status);
}
