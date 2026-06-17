package com.veloraa.discovery.api;

import java.util.UUID;

/** A lead as an organization sees it: the global business data + the org's pipeline state. */
public record LeadView(
        UUID orgLeadId,
        UUID leadId,
        String name,
        String category,
        String city,
        String country,
        String address,
        String phone,
        String email,
        String website,
        boolean hasWebsite,
        LeadStage stage,
        boolean saved) {
}
