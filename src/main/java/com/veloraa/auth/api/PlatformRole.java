package com.veloraa.auth.api;

/**
 * Platform-wide role, distinct from a user's role within an organization
 * (see {@code com.veloraa.org.api.OrgRole}). An org OWNER is NOT a platform ADMIN.
 */
public enum PlatformRole {
    /** Ordinary end user. */
    USER,
    /** Veloraa staff with access to platform admin functions. */
    ADMIN
}
