package com.veloraa.feedback.internal;

import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.feedback.api.FeedbackSummary;
import com.veloraa.feedback.api.FeedbackView;
import com.veloraa.shared.error.AppException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Stores product reviews; lets admins read them (and, later, publish them as testimonials). */
@Service
public class FeedbackService {

    private static final int MAX_LIST = 200;

    private final FeedbackRepository feedback;
    private final UserDirectoryFacade users;
    private final AlertFacade alerts;

    FeedbackService(FeedbackRepository feedback, UserDirectoryFacade users, AlertFacade alerts) {
        this.feedback = feedback;
        this.users = users;
        this.alerts = alerts;
    }

    @Transactional
    public void submit(UUID userId, UUID organizationId, int rating, String comment) {
        if (rating < 1 || rating > 5) {
            throw AppException.validation("Rating must be between 1 and 5 stars.");
        }
        String body = comment == null ? null : comment.strip();
        if (body != null && body.length() > 2000) {
            body = body.substring(0, 2000);
        }
        feedback.save(new Feedback(userId, organizationId, rating, body));

        // Let platform admins know feedback came in (don't notify the submitter if they're an admin).
        List<UUID> adminIds = users.adminUserIds().stream().filter(id -> !id.equals(userId)).toList();
        String who = users.findContact(userId).map(UserDirectoryFacade.UserContact::name).orElse("A user");
        alerts.toUsers(adminIds, null, AlertCategory.PLATFORM, AlertSeverity.INFO, "FEEDBACK",
                "New feedback (" + rating + "★)",
                who + (body == null || body.isBlank() ? " left a rating." : ": \"" + truncate(body) + "\""), "/admin");
    }

    @Transactional(readOnly = true)
    public FeedbackSummary summary() {
        return new FeedbackSummary(feedback.count(), Math.round(feedback.averageRating() * 10.0) / 10.0);
    }

    @Transactional(readOnly = true)
    public List<FeedbackView> listAll() {
        List<Feedback> rows = feedback.findByOrderByCreatedAtDesc(PageRequest.of(0, MAX_LIST)).getContent();
        Map<UUID, String> emails = users.emailsByIds(rows.stream().map(Feedback::getUserId).toList());
        return rows.stream().map(f -> {
            String email = emails.getOrDefault(f.getUserId(), "—");
            String name = users.findContact(f.getUserId()).map(UserDirectoryFacade.UserContact::name).orElse(email);
            return new FeedbackView(f.getId(), f.getRating(), f.getComment(), name, email,
                    f.isPublished(), f.getCreatedAt());
        }).toList();
    }

    @Transactional
    public void setPublished(UUID id, boolean published) {
        feedback.findById(id).ifPresent(f -> f.setPublished(published));
    }

    private static String truncate(String s) {
        return s.length() > 80 ? s.substring(0, 80) + "…" : s;
    }
}
