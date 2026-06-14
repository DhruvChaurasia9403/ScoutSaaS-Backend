package com.veloraa.support.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.support.api.SupportFacade;
import com.veloraa.support.api.TicketView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** User-facing support tickets. Admin listing/triage lives under /api/v1/admin/tickets. */
@RestController
@RequestMapping("/api/v1/tickets")
class SupportController {

    private final SupportFacade support;

    SupportController(SupportFacade support) {
        this.support = support;
    }

    @PostMapping
    TicketView create(@AuthenticationPrincipal AuthPrincipal principal, @Valid @RequestBody CreateTicketRequest body) {
        return support.create(principal.userId(), principal.email(), body.organizationId(),
                body.subject(), body.description(), body.pageUrl());
    }

    @GetMapping
    List<TicketView> mine(@AuthenticationPrincipal AuthPrincipal principal) {
        return support.listForUser(principal.userId());
    }

    record CreateTicketRequest(@NotBlank String subject, @NotBlank String description,
                               String pageUrl, UUID organizationId) {
    }
}
