package com.veloraa.admin.api;

import com.veloraa.analytics.api.DashboardView;

import java.util.List;
import java.util.UUID;

/** Full admin view of one org: meta, members, credit balance, and its analytics dashboard. */
public record AdminOrgDetailView(
        UUID id,
        String name,
        boolean personal,
        String ownerEmail,
        int creditBalance,
        String planCode,
        List<AdminMemberView> members,
        DashboardView dashboard) {
}
