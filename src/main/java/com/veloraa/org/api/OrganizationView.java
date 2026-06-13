package com.veloraa.org.api;

import java.util.UUID;

/** Read model of an organization for other modules and the API layer. */
public record OrganizationView(UUID id, String name, String slug, boolean personal) {
}
