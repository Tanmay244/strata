package com.strata.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.common.Timestamps;
import com.strata.model.Client;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Behavior every {@link ClientStore} must share, run against each implementation by a subclass.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
abstract class ClientStoreContract {

  protected ClientStore store;

  /** Returns a store with no clients in it. */
  protected abstract ClientStore emptyStore();

  @BeforeEach
  void createStore() {
    store = emptyStore();
  }

  @Test
  void clientIdsAreUniqueAndPrefixed() {
    String first = store.newClientId();
    String second = store.newClientId();

    assertTrue(first.startsWith("cli-"));
    assertNotEquals(first, second);
  }

  @Test
  void savedClientIsFoundByTokenHash() {
    Client saved =
        store.save(new Client(store.newClientId(), "alice", hash('a'), Timestamps.now()));

    assertEquals(saved, store.findByTokenHash(hash('a')).orElseThrow());
  }

  @Test
  void unknownTokenHashIsEmpty() {
    store.save(new Client(store.newClientId(), "alice", hash('a'), Timestamps.now()));

    assertTrue(store.findByTokenHash(hash('b')).isEmpty());
  }

  /** Returns a 64-character value shaped like a SHA-256 hex digest. */
  private static String hash(char fill) {
    return String.valueOf(fill).repeat(64);
  }
}
