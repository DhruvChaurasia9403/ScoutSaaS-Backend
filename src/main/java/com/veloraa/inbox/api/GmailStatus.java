package com.veloraa.inbox.api;

/**
 * Whether a user has connected Gmail, which address, and whether the read scope
 * was granted (so the UI can prompt a reconnect to enable reply detection).
 */
public record GmailStatus(boolean connected, String email, boolean canRead) {
}
