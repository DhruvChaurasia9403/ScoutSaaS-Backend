package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;

import java.util.UUID;

/** The minimal user identity returned from provisioning, used to mint tokens. */
record ProvisionedUser(UUID userId, String email, PlatformRole role) {
}
