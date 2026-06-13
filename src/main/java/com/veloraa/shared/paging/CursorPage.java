package com.veloraa.shared.paging;

import java.util.List;

/**
 * Cursor-based page envelope used by all collection endpoints. Cursor pagination
 * (rather than offset/limit) keeps queries fast and stable on large, append-heavy
 * tables such as leads and the credit ledger.
 *
 * @param items      the page of results
 * @param nextCursor opaque cursor to fetch the next page, or {@code null} if none
 * @param hasMore    whether more results exist beyond this page
 */
public record CursorPage<T>(List<T> items, String nextCursor, boolean hasMore) {

    public static <T> CursorPage<T> of(List<T> items, String nextCursor) {
        return new CursorPage<>(items, nextCursor, nextCursor != null);
    }

    public static <T> CursorPage<T> last(List<T> items) {
        return new CursorPage<>(items, null, false);
    }
}
