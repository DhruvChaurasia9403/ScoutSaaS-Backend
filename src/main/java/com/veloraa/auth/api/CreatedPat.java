package com.veloraa.auth.api;

/** Result of creating a PAT: the raw token (shown ONCE) plus its metadata. */
public record CreatedPat(String token, PatView pat) {
}
