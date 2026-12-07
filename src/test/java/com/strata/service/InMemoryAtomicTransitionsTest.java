package com.strata.service;

import com.strata.store.InMemoryStore;
import com.strata.store.StrataStore;

/**
 * Runs {@link AtomicTransitionsContract} on {@link InMemoryStore}.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class InMemoryAtomicTransitionsTest extends AtomicTransitionsContract {

  @Override
  protected StrataStore emptyStore() {
    return new InMemoryStore();
  }
}
