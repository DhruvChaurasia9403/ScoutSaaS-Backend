package com.veloraa.support.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Support tickets: users raise them; operators view/triage them in the admin console. */
public interface SupportFacade {

    TicketView create(UUID userId, String userEmail, UUID organizationId,
                      String subject, String description, String pageUrl);

    /** The caller's own tickets, newest first. */
    List<TicketView> listForUser(UUID userId);

    /**
     * A page of tickets for the admin console, newest first. {@code status} null = all statuses.
     * Paginated so the console never loads the whole table (scales past 10k+ tickets).
     */
    List<TicketView> listAll(TicketStatus status, int page, int size);

    /** Ticket counts per status (for the triage-tab badges). */
    Map<TicketStatus, Long> statusCounts();

    /** Change a ticket's status (platform admin). */
    TicketView updateStatus(UUID ticketId, TicketStatus status);
}
