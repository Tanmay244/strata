package com.strata.store;

import com.strata.model.Client;
import java.util.Optional;

/**
 * Storage for registered clients. An interface so the in-memory version can later be replaced by
 * a database table without changing the service. AI-generated (Claude Code).
 */
public interface ClientStore {

  /** Returns a new unique client id such as {@code cli-1}. */
  String newClientId();

  /** Saves a client and returns it. */
  Client save(Client client);

  /** Finds the client whose token hashes to the given value. */
  Optional<Client> findByTokenHash(String tokenHash);
}
