package com.veloraa.shared.text;

import java.util.regex.Pattern;

/**
 * Lightweight, dependency-free email sanity checks shared across modules. This is a SYNTACTIC gate
 * only — it cannot prove an address actually exists (that's what bounce handling is for) — but it
 * cheaply rejects the junk that scraping/OSM tends to surface (placeholders, malformed strings,
 * asset filenames) so we never waste a send or a credit on something that can't possibly deliver.
 */
public final class EmailAddresses {

    // One @, a sane local part, a dotted domain with a 2+ char TLD. Deliberately conservative.
    private static final Pattern VALID = Pattern.compile(
            "^[A-Za-z0-9._%+\\-]{1,64}@[A-Za-z0-9.\\-]{1,255}\\.[A-Za-z]{2,}$");

    private EmailAddresses() {
    }

    /** True if {@code email} is a plausibly-deliverable address (syntactically valid, not a placeholder). */
    public static boolean isValid(String email) {
        if (email == null) {
            return false;
        }
        String e = email.strip().toLowerCase();
        if (e.isEmpty() || e.length() > 254 || e.contains("..") || e.startsWith(".")
                || e.contains("@.") || e.contains(".@")) {
            return false;
        }
        if (!VALID.matcher(e).matches()) {
            return false;
        }
        // Common scrape/asset/placeholder noise that is syntactically valid but never a real contact.
        return !(e.endsWith(".png") || e.endsWith(".jpg") || e.endsWith(".jpeg") || e.endsWith(".gif")
                || e.endsWith(".svg") || e.endsWith(".webp") || e.contains("@2x") || e.contains("@3x")
                || e.contains("example.com") || e.contains("example.org") || e.contains("yourdomain")
                || e.contains("domain.com") || e.contains("email.com") || e.contains("sentry")
                || e.contains("wixpress") || e.startsWith("u00"));
    }
}
