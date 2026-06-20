package com.veloraa.alerts.web;

import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertView;
import com.veloraa.auth.api.AuthPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The signed-in user's notification feed. Always scoped to the caller — never another user. */
@RestController
@RequestMapping("/api/v1/alerts")
class AlertController {

    private final AlertFacade alerts;

    AlertController(AlertFacade alerts) {
        this.alerts = alerts;
    }

    @GetMapping
    List<AlertView> list(@AuthenticationPrincipal AuthPrincipal principal,
                         @RequestParam(required = false) AlertCategory category,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "20") int size) {
        return alerts.list(principal.userId(), category, page, size);
    }

    /** Bell badge + per-tab counts in one call. */
    @GetMapping("/summary")
    SummaryResponse summary(@AuthenticationPrincipal AuthPrincipal principal) {
        UUID userId = principal.userId();
        return new SummaryResponse(alerts.unreadCount(userId), alerts.unreadByCategory(userId));
    }

    @PostMapping("/{id}/read")
    void markRead(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID id) {
        alerts.markRead(principal.userId(), id);
    }

    @PostMapping("/read-all")
    void markAllRead(@AuthenticationPrincipal AuthPrincipal principal,
                     @RequestParam(required = false) AlertCategory category) {
        alerts.markAllRead(principal.userId(), category);
    }

    record SummaryResponse(long unread, Map<AlertCategory, Long> byCategory) {
    }
}
