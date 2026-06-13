package com.veloraa.discovery.api;

import java.util.Map;

/** Lead counts for an org: the total and a breakdown by pipeline stage. */
public record LeadStats(long total, Map<LeadStage, Long> byStage) {
}
