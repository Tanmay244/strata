package com.strata.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.model.Client;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link InMemoryClientStore}: id allocation and lookup by token hash.
 *
 * <p>AI-assisted.
 */
class InMemoryClientStoreTest {

  private InMemoryClientStore store;

  @BeforeEach
  void setUp() {
    store = new InMemoryClientStore();
  }

  @Test
  void generatesSequentialClientIds() {
    assertEquals("cli-1", store.newClientId());
    assertEquals("cli-2", store.newClientId());
  }

  @Test
  void findsSavedClientByTokenHash() {
    Client saved = store.save(new Client("cli-1", "alice", "hash-a", Instant.EPOCH));

    assertEquals(saved, store.findByTokenHash("hash-a").orElseThrow());
  }

  @Test
  void returnsEmptyForUnknownHash() {
    store.save(new Client("cli-1", "alice", "hash-a", Instant.EPOCH));

    assertTrue(store.findByTokenHash("hash-b").isEmpty());
  }
}
