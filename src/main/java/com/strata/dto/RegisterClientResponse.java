package com.strata.dto;

import java.time.Instant;

/**
 * Response of {@code POST /clients}. The token is shown only here, once. AI-generated (Claude
 * Code).
 *
 * @param clientId unique id of the new client
 * @param name the registered name, trimmed
 * @param token secret bearer token to send in the Authorization header
 * @param createdAt registration time
 */
public record RegisterClientResponse(
    String clientId, String name, String token, Instant createdAt) {}
