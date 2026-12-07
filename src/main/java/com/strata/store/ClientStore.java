package com.strata.store;

import com.strata.model.Client;
import java.util.Optional;

/**
 * Persistence port for registered clients.
 *
 * <p>Kept as an interface so the in-memory implementation can be replaced by a database-backed
 * store (Flyway / Postgres in W2) without changing {@code ClientService}. Lookups are by token
 * hash, never by raw token.
 *
 * <p>AI-assisted; see docs/design/0001-client-identity.md.
 */
public interface ClientStore {

  /** Returns a new unique client id such as {@code cli-1}. */
  String newClientId();

  /** Saves a client and returns the saved record. */
  Client save(Client client);

  /** Finds the client whose stored token hash equals {@code tokenHash}. */
  Optional<Client> findByTokenHash(String tokenHash);
}
