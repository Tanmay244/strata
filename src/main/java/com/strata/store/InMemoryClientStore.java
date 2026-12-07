package com.strata.store;

import com.strata.model.Client;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Thread-safe in-memory {@link ClientStore}.
 *
 * <p>Clients are keyed by token hash. All registrations disappear when the process stops; that is
 * intentional until the Postgres-backed store lands.
 *
 * <p>AI-assisted; see docs/design/0001-client-identity.md.
 */
@Component
@ConditionalOnProperty(name = "strata.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryClientStore implements ClientStore {

  private final Map<String, Client> clientsByTokenHash = new ConcurrentHashMap<>();
  private final AtomicLong idCounter = new AtomicLong();

  @Override
  public String newClientId() {
    return "cli-" + idCounter.incrementAndGet();
  }

  @Override
  public Client save(Client client) {
    clientsByTokenHash.put(client.tokenHash(), client);
    return client;
  }

  @Override
  public Optional<Client> findByTokenHash(String tokenHash) {
    return Optional.ofNullable(clientsByTokenHash.get(tokenHash));
  }
}
