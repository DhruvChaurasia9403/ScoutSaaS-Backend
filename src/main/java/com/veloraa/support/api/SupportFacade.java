package com.veloraa.support.api;

import java.util.List;
import java.util.UUID;

/** Support tickets: users raise them; operators view/triage them in the admin console. */
public interface SupportFacade {

    TicketView create(UUID userId, String userEmail, UUID organizationId,
                      String subject, String description, String pageUrl);

    /** The caller's own tickets, newest first. */
    List<TicketView> listForUser(UUID userId);

    /** All tickets, newest first (platform admin). */
    List<TicketView> listAll();

    /** Change a ticket's status (platform admin). */
    TicketView updateStatus(UUID ticketId, TicketStatus status);
}
