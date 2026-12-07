package com.strata.store;

import com.strata.model.Analysis;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for analyses and the records that hang off them.
 *
 * <p>Services depend on this interface, not on a concrete store. {@link InMemoryStore} is the
 * default implementation and the test double; {@code JdbcStrataStore} keeps the same records in
 * Postgres when the {@code postgres} profile is active. Records returned by {@code find*} methods
 * may be fresh copies, so a service that changes a record must save it again.
 *
 * <p>AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
public interface StrataStore {

  /** Returns a new unique id such as {@code ana-1}. Ids are unique across all prefixes. */
  String newId(String prefix);

  /** Saves a new analysis or replaces the stored one with the same id. */
  Analysis saveAnalysis(Analysis analysis);

  /** Finds an analysis by id. */
  Optional<Analysis> findAnalysis(String analysisId);

  /** Saves a new piece of evidence or replaces the stored one with the same id. */
  Evidence saveEvidence(Evidence item);

  /** Returns all evidence submitted to an analysis, in no particular order. */
  List<Evidence> findEvidenceByAnalysis(String analysisId);

  /** Saves the consensus result of an analysis, replacing any earlier one for that analysis. */
  ConsensusResult saveConsensus(ConsensusResult result);

  /** Finds the consensus result computed for an analysis. */
  Optional<ConsensusResult> findConsensusByAnalysis(String analysisId);

  /** Saves the final decision of an analysis, replacing any earlier one for that analysis. */
  FinalDecision saveDecision(FinalDecision decision);

  /** Finds the final decision recorded for an analysis. */
  Optional<FinalDecision> findDecisionByAnalysis(String analysisId);
}
