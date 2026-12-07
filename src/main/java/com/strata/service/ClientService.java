package com.strata.service;

import com.strata.common.InvalidRequestException;
import com.strata.common.Timestamps;
import com.strata.dto.RegisterClientRequest;
import com.strata.dto.RegisterClientResponse;
import com.strata.model.Client;
import com.strata.store.ClientStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Registers client programs and authenticates them by bearer token.
 *
 * <p>Each successful registration returns a fresh token exactly once. Only the SHA-256 hash of
 * that token is stored, so a leaked client table cannot be used to impersonate callers. Tokens are
 * 32 random bytes encoded as URL-safe Base64 without padding. Design notes:
 * {@code docs/design/0001-client-identity.md}.
 *
 * <p>AI-assisted; see docs/design/0001-client-identity.md and the team AI usage logs.
 */
@Service
public class ClientService {

  /** Inclusive upper bound on the client display name length. */
  static final int MAX_NAME_LENGTH = 100;

  private static final int TOKEN_BYTES = 32;

  private final ClientStore store;
  private final SecureRandom random = new SecureRandom();

  /** Creates a service that persists clients through {@code store}. */
  public ClientService(ClientStore store) {
    this.store = store;
  }

  /**
   * Registers a new client and returns its id and one-time token.
   *
   * @throws InvalidRequestException when the body is missing or the name is blank or too long
   */
  public RegisterClientResponse register(RegisterClientRequest request) {
    if (request == null) {
      throw new InvalidRequestException("Request body is required");
    }
    String name = request.name() == null ? "" : request.name().strip();
    if (name.isEmpty()) {
      throw new InvalidRequestException("name is required");
    }
    if (name.length() > MAX_NAME_LENGTH) {
      throw new InvalidRequestException("name must be at most " + MAX_NAME_LENGTH + " characters");
    }

    String token = newToken();
    Client client =
        store.save(new Client(store.newClientId(), name, hash(token), Timestamps.now()));
    return new RegisterClientResponse(
        client.clientId(), client.name(), token, client.createdAt());
  }

  /** Returns the client id that owns {@code token}, or empty when the token is unknown. */
  public Optional<String> authenticate(String token) {
    if (token == null || token.isBlank()) {
      return Optional.empty();
    }
    return store.findByTokenHash(hash(token)).map(Client::clientId);
  }

  private String newToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** Returns the lowercase hex SHA-256 digest of {@code token}. */
  static String hash(String token) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
