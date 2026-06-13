package com.veloraa.auth.internal;

/** The identity Google returns for a signed-in user. */
record GoogleUser(String sub, String email, String name, String picture) {
}
