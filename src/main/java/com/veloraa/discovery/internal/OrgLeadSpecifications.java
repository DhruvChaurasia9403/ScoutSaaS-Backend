package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.LeadFilter;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.Niche;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Builds the roster-filter query with the Criteria API. Each filter contributes a predicate
 * ONLY when it is set, so the generated SQL never binds a placeholder collection or an
 * all-null IN-clause (the source of the earlier "invalid byte sequence 0x00" failure).
 *
 * <p>Stage lives on {@link OrgLead}; the niche category and contact channels live on the shared
 * {@link Lead}, so those are matched through a correlated EXISTS subquery — keeping the result a
 * clean OrgLead page.
 */
final class OrgLeadSpecifications {

    private OrgLeadSpecifications() {
    }

    static Specification<OrgLead> forFilter(UUID organizationId, LeadFilter filter) {
        LeadStage stage = filter.stage();
        String city = blankToNull(filter.city());
        Boolean hasEmail = filter.hasEmail();
        Boolean hasPhone = filter.hasPhone();
        Boolean hasWebsite = filter.hasWebsite();

        Niche niche = (filter.niche() == null || filter.niche().isBlank()) ? null : Niche.fromKey(filter.niche());
        Set<String> categories = niche == null ? Set.of()
                : Niche.acceptedValues(EnumSet.of(niche)).stream()
                        .map(v -> v.toLowerCase(Locale.ROOT))
                        .collect(Collectors.toSet());

        Boolean saved = filter.saved();

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("organizationId"), organizationId));
            if (stage != null) {
                predicates.add(cb.equal(root.get("stage"), stage));
            }
            if (saved != null) {
                predicates.add(cb.equal(root.get("saved"), saved));
            }

            // Lead-based filters → one correlated EXISTS against the global pool.
            boolean needsLeadJoin = !categories.isEmpty() || city != null
                    || hasEmail != null || hasPhone != null || hasWebsite != null;
            if (needsLeadJoin) {
                Subquery<Integer> sub = query.subquery(Integer.class);
                Root<Lead> lead = sub.from(Lead.class);
                List<Predicate> leadPredicates = new ArrayList<>();
                leadPredicates.add(cb.equal(lead.get("id"), root.get("leadId")));
                if (!categories.isEmpty()) {
                    leadPredicates.add(cb.lower(lead.get("category")).in(categories));
                }
                if (city != null) {
                    leadPredicates.add(cb.equal(cb.lower(lead.get("city")), city.toLowerCase(Locale.ROOT)));
                }
                if (hasEmail != null) {
                    leadPredicates.add(presence(cb, lead.get("email"), hasEmail));
                }
                if (hasPhone != null) {
                    leadPredicates.add(presence(cb, lead.get("phone"), hasPhone));
                }
                if (hasWebsite != null) {
                    leadPredicates.add(presence(cb, lead.get("website"), hasWebsite));
                }
                sub.select(cb.literal(1)).where(leadPredicates.toArray(new Predicate[0]));
                predicates.add(cb.exists(sub));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** Whether a text column carries a non-blank value ({@code want=true}) or is null/empty ({@code want=false}). */
    private static Predicate presence(jakarta.persistence.criteria.CriteriaBuilder cb,
                                      Expression<String> column, boolean want) {
        Predicate hasValue = cb.and(cb.isNotNull(column), cb.notEqual(column, ""));
        return want ? hasValue : cb.not(hasValue);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
