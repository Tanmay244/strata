package com.strata.dto;

import java.time.Instant;

/**
 * JSON response for {@code POST /clients}.
 *
 * <p>The {@code token} field appears only in this response. Callers must save it; the service
 * cannot re-issue the same value later.
 *
 * @param clientId unique id of the new client
 * @param name registered name after trimming
 * @param token secret bearer token for the {@code Authorization} header
 * @param createdAt registration timestamp
 */
public record RegisterClientResponse(
    String clientId, String name, String token, Instant createdAt) {}
