package com.strata.model;

import java.time.Instant;

/**
 * A registered client program. Only the SHA-256 hash of its token is stored.
 *
 * <p>AI-generated (Claude Code); see docs/design/0001-client-identity.md.
 *
 * @param clientId unique id assigned by the service, such as {@code cli-1}
 * @param name label chosen by the client at registration
 * @param tokenHash lowercase hex SHA-256 of the client's token
 * @param createdAt registration time
 */
public record Client(String clientId, String name, String tokenHash, Instant createdAt) {}
