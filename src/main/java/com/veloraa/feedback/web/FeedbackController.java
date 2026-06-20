package com.veloraa.feedback.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.api.PlatformRole;
import com.veloraa.feedback.api.FeedbackSummary;
import com.veloraa.feedback.api.FeedbackView;
import com.veloraa.feedback.internal.FeedbackService;
import com.veloraa.shared.error.AppException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Product reviews: any user can submit one; platform admins read (and may publish) them. */
@RestController
class FeedbackController {

    private final FeedbackService feedback;

    FeedbackController(FeedbackService feedback) {
        this.feedback = feedback;
    }

    @PostMapping("/api/v1/feedback")
    void submit(@AuthenticationPrincipal AuthPrincipal principal, @RequestBody SubmitRequest body) {
        feedback.submit(principal.userId(), body.organizationId(), body.rating(), body.comment());
    }

    @GetMapping("/api/v1/admin/feedback")
    FeedbackListResponse list(@AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return new FeedbackListResponse(feedback.summary(), feedback.listAll());
    }

    @PostMapping("/api/v1/admin/feedback/{id}/publish")
    void publish(@PathVariable UUID id, @AuthenticationPrincipal AuthPrincipal principal,
                 @RequestBody PublishRequest body) {
        requireAdmin(principal);
        feedback.setPublished(id, body.published());
    }

    private static void requireAdmin(AuthPrincipal principal) {
        if (principal == null || principal.role() != PlatformRole.ADMIN) {
            throw AppException.forbidden("Platform admin access required.");
        }
    }

    record SubmitRequest(int rating, String comment, UUID organizationId) {
    }

    record PublishRequest(boolean published) {
    }

    record FeedbackListResponse(FeedbackSummary summary, List<FeedbackView> items) {
    }
}
