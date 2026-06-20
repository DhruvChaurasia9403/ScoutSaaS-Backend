package com.veloraa.alerts.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * In-app notification feed ("notification center"). Event sources CREATE alerts via the {@code to*}
 * methods; the SPA reads them via the query methods. Plan/role gating happens at the call site (the
 * producer only creates an alert for recipients who should get it), which keeps the panel data-driven
 * and correct across plan up/downgrades, role changes, and multi-workspace membership.
 *
 * <p>Distinct from the email {@code mail.NotificationFacade}: that sends external email; this records
 * the durable in-app feed (and keeps working even when outbound email is paused).
 */
public interface AlertFacade {

    /** Notify a single user (optionally scoped to an org). Never throws — notification is best-effort. */
    void toUser(UUID userId, UUID organizationId, AlertCategory category, AlertSeverity severity,
                String type, String title, String body, String linkPath);

    /** Notify an explicit set of users (e.g. platform admins resolved by the caller). */
    void toUsers(Collection<UUID> userIds, UUID organizationId, AlertCategory category, AlertSeverity severity,
                 String type, String title, String body, String linkPath);

    /**
     * Notify every member of an org (resolved here), optionally excluding the actor who triggered it
     * so people aren't notified of their own actions.
     */
    void toOrgMembers(UUID organizationId, UUID excludeUserId, AlertCategory category, AlertSeverity severity,
                      String type, String title, String body, String linkPath);

    /** A page of a user's notifications across ALL their workspaces, newest first; null category = all. */
    List<AlertView> list(UUID userId, AlertCategory category, int page, int size);

    /** Total unread count for the bell badge. */
    long unreadCount(UUID userId);

    /** Unread counts per category, for the per-tab badges (only non-zero entries). */
    Map<AlertCategory, Long> unreadByCategory(UUID userId);

    /** Mark one notification read (no-op if it isn't the user's). */
    void markRead(UUID userId, UUID alertId);

    /** Mark all the user's notifications read, or just one category when given. */
    void markAllRead(UUID userId, AlertCategory category);
}
