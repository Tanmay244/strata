package com.strata.store;

import com.strata.model.Client;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/** In-memory client store. Registered clients are lost when the application stops. */
@Component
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
