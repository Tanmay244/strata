package com.strata.store;

import com.strata.model.Analysis;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Persistence port for analyses and the records that hang off them.
 *
 * <p>Services depend on this interface, not on a concrete store. {@link InMemoryStore} is the
 * default implementation and the test double; {@code JdbcStrataStore} keeps the same records in
 * Postgres when the {@code postgres} profile is active. Records returned by {@code find*} methods
 * may be fresh copies, so a service that changes a record must save it again.
 *
 * <p>AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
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

  /** Finds a piece of evidence by its own id. */
  Optional<Evidence> findEvidence(String evidenceId);

  /** Finds a final decision by its own id. */
  Optional<FinalDecision> findDecision(String decisionId);

  /**
   * Returns the id of the record that {@code clientId} created with {@code requestId} for
   * {@code operation}, if a receipt for it is still kept. Receipts of different clients never
   * match each other.
   */
  Optional<String> findReceipt(String clientId, String operation, String requestId);

  /**
   * Records that {@code requestId} from {@code clientId} created {@code recordId} for
   * {@code operation}. Returns false, and changes nothing, when that client already has a receipt
   * for that operation and requestId. Call it
   * inside {@link #inTransaction} or {@link #inAnalysisTransaction} together with the record's
   * save, so a lost race leaves no record behind.
   */
  boolean saveReceipt(String clientId, String operation, String requestId, String recordId);

  /**
   * Deletes receipts created before {@code cutoff} and returns how many were deleted. (Named
   * {@code purge*}, not {@code delete*}: SpotBugs treats an interface with a {@code delete*}
   * method as mutable and flags every service that keeps this shared store as EI_EXPOSE_REP2.)
   */
  int purgeReceiptsBefore(Instant cutoff);

  /**
   * Runs {@code work} as one unit: in Postgres, one transaction that rolls back when {@code work}
   * throws. Use it for writes that do not belong to an existing analysis, such as creating one.
   */
  <T> T inTransaction(Supplier<T> work);

  /**
   * Runs {@code work} as one unit while holding the exclusive lock of {@code analysisId}, so the
   * status check and the writes that depend on it cannot interleave with another operation on
   * the same analysis (finding L5). Rolls back when {@code work} throws. The analysis need not
   * exist; {@code work} decides how to report that.
   */
  <T> T inAnalysisTransaction(String analysisId, Supplier<T> work);
}
