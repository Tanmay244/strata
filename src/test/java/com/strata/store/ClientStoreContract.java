package com.strata.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.common.Timestamps;
import com.strata.model.Client;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
  @DisplayName("C1 | Client ids are unique and carry the cli- prefix")
  void clientIdsAreUniqueAndPrefixed() {
    String first = store.newClientId();
    String second = store.newClientId();

    assertTrue(first.startsWith("cli-"));
    assertNotEquals(first, second);
  }

  @Test
  @DisplayName("C2 | A saved client is found by its token hash")
  void savedClientIsFoundByTokenHash() {
    Client saved =
        store.save(new Client(store.newClientId(), "alice", hash('a'), Timestamps.now()));

    assertEquals(saved, store.findByTokenHash(hash('a')).orElseThrow());
  }

  @Test
  @DisplayName("C3 | An unknown token hash is empty")
  void unknownTokenHashIsEmpty() {
    store.save(new Client(store.newClientId(), "alice", hash('a'), Timestamps.now()));

    assertTrue(store.findByTokenHash(hash('b')).isEmpty());
  }

  /** Returns a 64-character value shaped like a SHA-256 hex digest. */
  private static String hash(char fill) {
    return String.valueOf(fill).repeat(64);
  }
}
