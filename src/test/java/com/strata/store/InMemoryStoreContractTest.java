package com.strata.store;

/**
 * Runs the shared {@link StrataStoreContract} against {@link InMemoryStore}.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class InMemoryStoreContractTest extends StrataStoreContract {

  @Override
  protected StrataStore emptyStore() {
    return new InMemoryStore();
  }
}
