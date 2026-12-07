package com.strata.store;

/**
 * Runs the shared {@link ClientStoreContract} against {@link InMemoryClientStore}.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class InMemoryClientStoreContractTest extends ClientStoreContract {

  @Override
  protected ClientStore emptyStore() {
    return new InMemoryClientStore();
  }
}
