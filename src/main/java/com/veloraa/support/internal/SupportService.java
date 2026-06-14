package com.veloraa.support.internal;

import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.tx.AfterCommit;
import com.veloraa.support.api.SupportFacade;
import com.veloraa.support.api.TicketStatus;
import com.veloraa.support.api.TicketView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
class SupportService implements SupportFacade {

    private final TicketRepository tickets;
    private final NotificationFacade notifications;
    private final SupportProperties properties;

    SupportService(TicketRepository tickets, NotificationFacade notifications, SupportProperties properties) {
        this.tickets = tickets;
        this.notifications = notifications;
        this.properties = properties;
    }

    @Override
    @Transactional
    public TicketView create(UUID userId, String userEmail, UUID organizationId,
                             String subject, String description, String pageUrl) {
        if (subject == null || subject.isBlank() || subject.length() > 200) {
            throw AppException.validation("A short subject is required (max 200 characters).");
        }
        if (description == null || description.isBlank()) {
            throw AppException.validation("Please describe what went wrong.");
        }
        Ticket ticket = tickets.save(new Ticket(userId, userEmail, organizationId,
                subject.trim(), description.trim(), pageUrl));

        // Alert the operator(s) after commit (best-effort).
        List<String> alertTo = properties.getAlertEmails();
        if (alertTo != null && !alertTo.isEmpty()) {
            String subj = ticket.getSubject();
            String desc = ticket.getDescription();
            String page = ticket.getPageUrl();
            AfterCommit.run(() -> notifications.sendTicketRaised(alertTo, userEmail, subj, desc, page));
        }
        return toView(ticket);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TicketView> listForUser(UUID userId) {
        return tickets.findByUserIdOrderByCreatedAtDesc(userId).stream().map(SupportService::toView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TicketView> listAll() {
        return tickets.findAllByOrderByCreatedAtDesc().stream().map(SupportService::toView).toList();
    }

    @Override
    @Transactional
    public TicketView updateStatus(UUID ticketId, TicketStatus status) {
        Ticket ticket = tickets.findById(ticketId)
                .orElseThrow(() -> AppException.notFound("Ticket not found: " + ticketId));
        ticket.changeStatus(status);
        return toView(ticket);
    }

    private static TicketView toView(Ticket t) {
        return new TicketView(t.getId(), t.getUserEmail(), t.getOrganizationId(), t.getSubject(),
                t.getDescription(), t.getPageUrl(), t.getStatus(), t.getCreatedAt());
    }
}
