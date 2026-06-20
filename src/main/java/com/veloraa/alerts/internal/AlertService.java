package com.veloraa.alerts.internal;

import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.alerts.api.AlertView;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMemberView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Creates + serves in-app notifications. Creation is best-effort and isolated: a notification must
 * never break the business action that produced it, so every {@code to*} method swallows its own
 * failures. Recipient gating (who is eligible) is the CALLER's job; this just persists + reads.
 */
@Service
class AlertService implements AlertFacade {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    private static final int MAX_PER_USER = 200;   // retention cap, enforced by the nightly sweep
    private static final int MAX_PAGE_SIZE = 50;

    private final AlertRepository alerts;
    private final OrgFacade orgs;

    AlertService(AlertRepository alerts, OrgFacade orgs) {
        this.alerts = alerts;
        this.orgs = orgs;
    }

    @Override
    public void toUser(UUID userId, UUID organizationId, AlertCategory category, AlertSeverity severity,
                       String type, String title, String body, String linkPath) {
        if (userId == null) {
            return;
        }
        save(List.of(userId), organizationId, category, severity, type, title, body, linkPath);
    }

    @Override
    public void toUsers(Collection<UUID> userIds, UUID organizationId, AlertCategory category, AlertSeverity severity,
                        String type, String title, String body, String linkPath) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        save(new LinkedHashSet<>(userIds), organizationId, category, severity, type, title, body, linkPath);
    }

    @Override
    public void toOrgMembers(UUID organizationId, UUID excludeUserId, AlertCategory category, AlertSeverity severity,
                             String type, String title, String body, String linkPath) {
        if (organizationId == null) {
            return;
        }
        try {
            Set<UUID> recipients = new LinkedHashSet<>();
            for (OrgMemberView member : orgs.membersOf(organizationId)) {
                if (excludeUserId == null || !member.userId().equals(excludeUserId)) {
                    recipients.add(member.userId());
                }
            }
            save(recipients, organizationId, category, severity, type, title, body, linkPath);
        } catch (RuntimeException e) {
            log.warn("Alert fan-out to org {} failed (ignored): {}", organizationId, e.toString());
        }
    }

    private void save(Collection<UUID> userIds, UUID organizationId, AlertCategory category, AlertSeverity severity,
                      String type, String title, String body, String linkPath) {
        if (title == null || title.isBlank()) {
            return;
        }
        try {
            for (UUID userId : userIds) {
                if (userId == null) {
                    continue;
                }
                alerts.save(new Alert(userId, organizationId, category, severity, type,
                        trim(title, 200), trim(body, 1000), trim(linkPath, 300)));
            }
        } catch (RuntimeException e) {
            log.warn("Could not persist alert(s) of type {} (ignored): {}", type, e.toString());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AlertView> list(UUID userId, AlertCategory category, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        PageRequest pageable = PageRequest.of(safePage, safeSize);
        var result = category == null
                ? alerts.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                : alerts.findByUserIdAndCategoryOrderByCreatedAtDesc(userId, category, pageable);
        return result.map(AlertService::toView).getContent();
    }

    @Override
    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return alerts.countByUserIdAndReadAtIsNull(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<AlertCategory, Long> unreadByCategory(UUID userId) {
        Map<AlertCategory, Long> counts = new EnumMap<>(AlertCategory.class);
        for (AlertRepository.CategoryCount row : alerts.unreadByCategory(userId)) {
            counts.put(row.getCategory(), row.getCnt());
        }
        return counts;
    }

    @Override
    @Transactional
    public void markRead(UUID userId, UUID alertId) {
        alerts.markRead(userId, alertId, Instant.now());
    }

    @Override
    @Transactional
    public void markAllRead(UUID userId, AlertCategory category) {
        if (category == null) {
            alerts.markAllRead(userId, Instant.now());
        } else {
            alerts.markCategoryRead(userId, category, Instant.now());
        }
    }

    /** Nightly housekeeping: keep the feed bounded to the newest {@value #MAX_PER_USER} per user. */
    @Scheduled(cron = "${veloraa.alerts.prune-cron:0 30 4 * * *}")
    @Transactional
    void prune() {
        try {
            int removed = alerts.pruneBeyond(MAX_PER_USER);
            if (removed > 0) {
                log.info("Alert retention sweep removed {} old notification(s).", removed);
            }
        } catch (RuntimeException e) {
            log.warn("Alert retention sweep failed (ignored): {}", e.toString());
        }
    }

    private static AlertView toView(Alert a) {
        return new AlertView(a.getId(), a.getCategory(), a.getSeverity(), a.getType(), a.getTitle(),
                a.getBody(), a.getLinkPath(), a.getOrganizationId(), a.isRead(), a.getCreatedAt());
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        return v.length() > max ? v.substring(0, max) : v;
    }
}
