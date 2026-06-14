package com.veloraa.discovery.api;

import java.util.List;

/**
 * A numbered page of leads for the roster UI. Offset/numbered paging (rather than
 * the cursor envelope used for append-heavy feeds) is deliberate here: the roster
 * shows page numbers and a total so the user can see the size of their pipeline.
 *
 * @param items      the page of leads (at most {@code size})
 * @param page       zero-based page index
 * @param size       page size requested
 * @param total      total leads matching the filter
 * @param totalPages total number of pages (at least 1)
 * @param hasMore    whether a next page exists
 */
public record LeadPage(
        List<LeadView> items,
        int page,
        int size,
        long total,
        int totalPages,
        boolean hasMore) {

    public static LeadPage of(List<LeadView> items, int page, int size, long total) {
        int totalPages = size > 0 ? (int) Math.max(1, Math.ceil((double) total / size)) : 1;
        boolean hasMore = (long) (page + 1) * size < total;
        return new LeadPage(items, page, size, total, totalPages, hasMore);
    }
}
