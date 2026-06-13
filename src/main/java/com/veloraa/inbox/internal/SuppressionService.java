package com.veloraa.inbox.internal;

import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.inbox.api.SuppressionView;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
class SuppressionService implements SuppressionFacade {

    private final EmailSuppressionRepository suppressions;
    private final GlobalSuppressionRepository globalSuppressions;
    private final ContactPolicyProperties properties;

    SuppressionService(EmailSuppressionRepository suppressions, GlobalSuppressionRepository globalSuppressions,
                       ContactPolicyProperties properties) {
        this.suppressions = suppressions;
        this.globalSuppressions = globalSuppressions;
        this.properties = properties;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSuppressed(UUID organizationId, String email) {
        String normalized = normalize(email);
        if (normalized == null) {
            return false;
        }
        return suppressions.existsByOrganizationIdAndEmail(organizationId, normalized)
                || globalSuppressions.existsByEmailHash(hash(normalized));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isGloballySuppressed(String email) {
        String normalized = normalize(email);
        return normalized != null && globalSuppressions.existsByEmailHash(hash(normalized));
    }

    @Override
    @Transactional
    public SuppressionView suppress(UUID organizationId, String email, String reason) {
        String normalized = normalize(email);
        if (normalized == null) {
            throw AppException.validation("Email is required.");
        }
        EmailSuppression entry = suppressions.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream()
                .filter(s -> s.getEmail().equals(normalized))
                .findFirst()
                .orElseGet(() -> suppressions.save(new EmailSuppression(organizationId, normalized, reason)));
        return toView(entry);
    }

    @Override
    @Transactional
    public void suppressGlobally(String email, String reason) {
        String normalized = normalize(email);
        if (normalized == null) {
            return;
        }
        String emailHash = hash(normalized);
        if (!globalSuppressions.existsByEmailHash(emailHash)) {
            globalSuppressions.save(new GlobalSuppression(emailHash, reason == null ? "MANUAL" : reason));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<SuppressionView> list(UUID organizationId) {
        return suppressions.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream()
                .map(SuppressionService::toView).toList();
    }

    private String hash(String normalizedEmail) {
        return EmailHash.of(normalizedEmail, properties.getEmailHashSalt());
    }

    private static SuppressionView toView(EmailSuppression entry) {
        return new SuppressionView(entry.getEmail(), entry.getReason(), entry.getCreatedAt());
    }

    private static String normalize(String email) {
        return email == null || email.isBlank() ? null : email.trim().toLowerCase();
    }
}
