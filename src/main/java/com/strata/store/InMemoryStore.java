package com.strata.store;

import com.strata.common.Timestamps;
import com.strata.model.Analysis;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * In-memory {@link StrataStore}, used by default and as the test double. Data is lost when the
 * application stops. Active unless {@code strata.store=postgres}.
 *
 * <p>Every method synchronizes on one private lock, and {@link #inTransaction} and
 * {@link #inAnalysisTransaction} hold that same lock for the whole unit of work. One lock for all
 * analyses is coarser than the Postgres row lock, but it gives the same guarantee: no operation
 * sees another one half done. Unlike Postgres there is no rollback, so callers claim a receipt
 * before saving the record it points to.
 *
 * <p>Evidence is indexed by analysis so reading one analysis does not scan all evidence (L11).
 * AI-assisted (Claude Code) for the W2 receipts, locking and index; see
 * docs/ai-usage/tushar-mittal.md.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@Component
@ConditionalOnProperty(name = "strata.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryStore implements StrataStore {

  private final Map<String, Analysis> analyses = new ConcurrentHashMap<>();
  private final Map<String, Evidence> evidenceById = new ConcurrentHashMap<>();
  private final Map<String, Map<String, Evidence>> evidenceByAnalysis = new ConcurrentHashMap<>();
  private final Map<String, String> indexedAnalysis = new ConcurrentHashMap<>();
  private final Map<String, ConsensusResult> consensusResults = new ConcurrentHashMap<>();
  private final Map<String, FinalDecision> decisionsByAnalysis = new ConcurrentHashMap<>();
  private final Map<String, FinalDecision> decisionsById = new ConcurrentHashMap<>();
  private final Map<ReceiptKey, Receipt> receipts = new ConcurrentHashMap<>();
  private final Object lock = new Object();
  private long idCounter;

  /** Returns a new unique id such as {@code ana-1}. */
  @Override
  public String newId(String prefix) {
    synchronized (lock) {
      idCounter++;
      return prefix + "-" + idCounter;
    }
  }

  /** Saves or replaces an analysis. */
  @Override
  public Analysis saveAnalysis(Analysis analysis) {
    synchronized (lock) {
      analyses.put(analysis.getAnalysisId(), analysis);
      return analysis;
    }
  }

  /** Finds an analysis by id. */
  @Override
  public Optional<Analysis> findAnalysis(String analysisId) {
    synchronized (lock) {
      return Optional.ofNullable(analyses.get(analysisId));
    }
  }

  /** Saves or replaces a piece of evidence, keeping the per-analysis index in step. */
  @Override
  public Evidence saveEvidence(Evidence item) {
    synchronized (lock) {
      evidenceById.put(item.getEvidenceId(), item);
      // Look up where the id was indexed, not the saved object's analysisId: a caller may have
      // changed the analysis on the very object this store returned earlier.
      String indexedUnder = indexedAnalysis.put(item.getEvidenceId(), item.getAnalysisId());
      if (indexedUnder != null) {
        evidenceByAnalysis.get(indexedUnder).remove(item.getEvidenceId());
      }
      evidenceByAnalysis.computeIfAbsent(item.getAnalysisId(), id -> new LinkedHashMap<>())
          .put(item.getEvidenceId(), item);
      return item;
    }
  }

  /** Returns all evidence submitted to an analysis. */
  @Override
  public List<Evidence> findEvidenceByAnalysis(String analysisId) {
    synchronized (lock) {
      return new ArrayList<>(evidenceByAnalysis.getOrDefault(analysisId, Map.of()).values());
    }
  }

  /** Saves or replaces a consensus result. */
  @Override
  public ConsensusResult saveConsensus(ConsensusResult result) {
    synchronized (lock) {
      consensusResults.put(result.getAnalysisId(), result);
      return result;
    }
  }

  /** Finds the consensus result computed for an analysis. */
  @Override
  public Optional<ConsensusResult> findConsensusByAnalysis(String analysisId) {
    synchronized (lock) {
      return Optional.ofNullable(consensusResults.get(analysisId));
    }
  }

  /** Saves or replaces a final decision. */
  @Override
  public FinalDecision saveDecision(FinalDecision decision) {
    synchronized (lock) {
      FinalDecision previous = decisionsByAnalysis.put(decision.getAnalysisId(), decision);
      if (previous != null) {
        decisionsById.remove(previous.getDecisionId());
      }
      decisionsById.put(decision.getDecisionId(), decision);
      return decision;
    }
  }

  /** Finds the final decision recorded for an analysis. */
  @Override
  public Optional<FinalDecision> findDecisionByAnalysis(String analysisId) {
    synchronized (lock) {
      return Optional.ofNullable(decisionsByAnalysis.get(analysisId));
    }
  }

  /** Finds a piece of evidence by its own id. */
  @Override
  public Optional<Evidence> findEvidence(String evidenceId) {
    synchronized (lock) {
      return Optional.ofNullable(evidenceById.get(evidenceId));
    }
  }

  /** Finds a final decision by its own id. */
  @Override
  public Optional<FinalDecision> findDecision(String decisionId) {
    synchronized (lock) {
      return Optional.ofNullable(decisionsById.get(decisionId));
    }
  }

  /** Returns the record id stored for the client, operation and requestId. */
  @Override
  public Optional<String> findReceipt(String clientId, String operation, String requestId) {
    synchronized (lock) {
      return Optional.ofNullable(receipts.get(new ReceiptKey(clientId, operation, requestId)))
          .map(Receipt::recordId);
    }
  }

  /** Stores a receipt unless the client already has one for the operation and requestId. */
  @Override
  public boolean saveReceipt(
      String clientId, String operation, String requestId, String recordId) {
    synchronized (lock) {
      return receipts.putIfAbsent(
          new ReceiptKey(clientId, operation, requestId),
          new Receipt(recordId, Timestamps.now())) == null;
    }
  }

  /** Deletes receipts created before the cutoff. */
  @Override
  public int purgeReceiptsBefore(Instant cutoff) {
    synchronized (lock) {
      int before = receipts.size();
      receipts.values().removeIf(receipt -> receipt.createdAt().isBefore(cutoff));
      return before - receipts.size();
    }
  }

  /** Runs the work while holding this store's lock. */
  @Override
  public <T> T inTransaction(Supplier<T> work) {
    synchronized (lock) {
      return work.get();
    }
  }

  /** Runs the work while holding this store's lock, which covers every analysis. */
  @Override
  public <T> T inAnalysisTransaction(String analysisId, Supplier<T> work) {
    synchronized (lock) {
      return work.get();
    }
  }

  /** Removes all data. Intended for tests. */
  public void reset() {
    synchronized (lock) {
      analyses.clear();
      evidenceById.clear();
      evidenceByAnalysis.clear();
      indexedAnalysis.clear();
      consensusResults.clear();
      decisionsByAnalysis.clear();
      decisionsById.clear();
      receipts.clear();
      idCounter = 0;
    }
  }

  private record ReceiptKey(String clientId, String operation, String requestId) {}

  private record Receipt(String recordId, Instant createdAt) {}
}
