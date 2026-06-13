package com.veloraa.analytics.api;

import java.util.UUID;

/** Read-only analytics, composed from each module's own stats (no cross-module table access). */
public interface AnalyticsFacade {

    DashboardView dashboard(UUID organizationId);
}
