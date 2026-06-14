package com.veloraa.auth.internal;

enum UserStatus {
    ACTIVE,
    SUSPENDED,
    /** Soft-deleted + anonymized at the user's request (cannot authenticate). */
    DELETED
}
