package com.veloraa.admin.web;

import com.veloraa.admin.api.AdminFacade;
import com.veloraa.admin.api.AdminGeoView;
import com.veloraa.admin.api.AdminOrgDetailView;
import com.veloraa.admin.api.AdminOrgRow;
import com.veloraa.admin.api.PlatformStatsView;
import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.api.PlatformRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.support.api.TicketStatus;
import com.veloraa.support.api.TicketView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Platform-operator console. Every endpoint requires the platform ADMIN role. */
@RestController
@RequestMapping("/api/v1/admin")
class AdminController {

    private final AdminFacade admin;

    AdminController(AdminFacade admin) {
        this.admin = admin;
    }

    @GetMapping("/stats")
    PlatformStatsView stats(@AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return admin.platformStats();
    }

    @GetMapping("/orgs")
    List<AdminOrgRow> orgs(@RequestParam(required = false) String q,
                           @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return admin.listOrgs(q);
    }

    @GetMapping("/geo")
    AdminGeoView geo(@AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return admin.geoActivity();
    }

    @GetMapping("/tickets")
    List<TicketView> tickets(@AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return admin.listTickets();
    }

    @PatchMapping("/tickets/{ticketId}")
    TicketView updateTicket(@PathVariable UUID ticketId,
                            @RequestBody UpdateTicketRequest request,
                            @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return admin.updateTicketStatus(ticketId, request.status());
    }

    @GetMapping("/orgs/{orgId}")
    AdminOrgDetailView orgDetail(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return admin.orgDetail(orgId);
    }

    @PostMapping("/orgs/{orgId}/credits")
    AdminOrgDetailView adjustCredits(@PathVariable UUID orgId,
                                     @RequestBody AdjustCreditsRequest request,
                                     @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        admin.adjustCredits(orgId, request.amount(), request.reason(), principal.userId());
        return admin.orgDetail(orgId);
    }

    @PostMapping("/broadcast")
    Map<String, Object> broadcast(@RequestBody BroadcastRequest request,
                                  @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        int recipients = admin.broadcast(request.subject(), request.message(), principal.userId());
        return Map.of("recipients", recipients);
    }

    private static void requireAdmin(AuthPrincipal principal) {
        if (principal == null || principal.role() != PlatformRole.ADMIN) {
            throw AppException.forbidden("Platform admin access required.");
        }
    }

    record AdjustCreditsRequest(int amount, String reason) {
    }

    record BroadcastRequest(String subject, String message) {
    }

    record UpdateTicketRequest(TicketStatus status) {
    }
}
