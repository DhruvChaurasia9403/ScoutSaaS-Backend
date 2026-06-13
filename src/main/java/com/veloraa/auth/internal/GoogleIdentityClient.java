package com.veloraa.auth.internal;

/**
 * Talks to Google's OAuth endpoints. Extracted behind an interface so the auth
 * flow can be tested without real network calls (tests provide a stub).
 */
interface GoogleIdentityClient {

    /** Build the consent-screen URL to redirect the browser to, carrying the CSRF state. */
    String authorizationUrl(String state);

    /** Exchange an authorization code for the signed-in user's identity. */
    GoogleUser exchangeCodeForUser(String code);
}
