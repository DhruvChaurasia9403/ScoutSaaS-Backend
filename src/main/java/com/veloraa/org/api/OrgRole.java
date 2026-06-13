package com.veloraa.org.api;

/**
 * A user's role within an organization (orthogonal to their platform role).
 * Ranked so access checks can express "at least ADMIN", etc.
 */
public enum OrgRole {
    MEMBER(1),
    ADMIN(2),
    OWNER(3);

    private final int rank;

    OrgRole(int rank) {
        this.rank = rank;
    }

    /** True if this role is at least as privileged as {@code minimum}. */
    public boolean satisfies(OrgRole minimum) {
        return this.rank >= minimum.rank;
    }
}
