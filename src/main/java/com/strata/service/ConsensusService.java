package com.strata.service;

import com.strata.common.Timestamps;
import com.strata.dto.ComputeConsensusResponse;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.store.StrataStore;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Business logic for Compute Consensus. W2 analysis locking AI-assisted (Claude Code); see
 * docs/ai-usage/tushar-mittal.md.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@Service
public class ConsensusService {

  private static final int MIN_POSITIVE_EVIDENCE_COUNT = 1;

  private final StrataStore store;

  public ConsensusService(StrataStore store) {
    this.store = store;
  }

  /**
   * Computes and stores the highest-confidence compatible claim. The status check, the evidence
   * read and the move to READY run as one unit under the analysis lock, so evidence submitted at
   * the same moment is either counted or rejected, never accepted after the fact (L5).
   */
  public ComputeConsensusResponse computeConsensus(String clientId, String analysisId) {
    requireAnalysisId(analysisId);
    return store.inAnalysisTransaction(analysisId, () -> computeLocked(clientId, analysisId));
  }

  private ComputeConsensusResponse computeLocked(String clientId, String analysisId) {
    Analysis analysis = findAnalysis(clientId, analysisId);
    if (analysis.getStatus() == AnalysisStatus.FINALIZED) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Finalized analysis cannot compute consensus");
    }
    ConsensusResult existingResult = store.findConsensusByAnalysis(analysisId).orElse(null);
    if (existingResult != null) {
      return toResponse(existingResult);
    }
    List<Evidence> acceptedEvidence = findAcceptedEvidence(analysisId);
    validateEvidenceCount(acceptedEvidence, analysis.getMinimumEvidenceCount());
    ConsensusSelection selection = selectConsensus(acceptedEvidence);
    ConsensusResult result = saveConsensus(analysisId, selection);
    markReady(analysis, result);
    return toResponse(result);
  }

  private static void requireAnalysisId(String analysisId) {
    if (analysisId == null || analysisId.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "analysisId is required");
    }
  }

  private Analysis findAnalysis(String clientId, String analysisId) {
    // Another client's analysis answers exactly like an unknown one.
    return store.findAnalysis(analysisId)
        .filter(found -> found.isOwnedBy(clientId))
        .orElseThrow(() -> new ResponseStatusException(
            HttpStatus.NOT_FOUND, "Analysis does not exist"));
  }

  private List<Evidence> findAcceptedEvidence(String analysisId) {
    return store.findEvidenceByAnalysis(analysisId).stream()
        .filter(item -> item.getAcceptanceStatus() == AcceptanceStatus.ACCEPTED)
        // AI-assisted ordering for L9.
        .sorted(Evidence.BY_ID)
        .toList();
  }

  private static void validateEvidenceCount(List<Evidence> evidence, int minimumEvidenceCount) {
    if (minimumEvidenceCount < MIN_POSITIVE_EVIDENCE_COUNT) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Analysis minimum evidence count must be positive");
    }
    if (evidence.size() < minimumEvidenceCount) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Minimum evidence count has not been met");
    }
  }

  private static ConsensusSelection selectConsensus(List<Evidence> evidence) {
    Map<String, ClaimGroup> groups = new ConcurrentHashMap<>();
    double totalWeight = 0;
    for (Evidence item : evidence) {
      validateEvidence(item);
      double confidence = item.getNormalizedConfidenceScore();
      totalWeight += confidence;
      ClaimGroup group = groups.computeIfAbsent(
          normalize(item.getClaim()), key -> new ClaimGroup(item.getClaim()));
      group.add(confidence);
    }
    if (totalWeight <= 0) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Accepted evidence must have positive confidence");
    }

    ClaimGroup winner = groups.values().stream()
        .max(Comparator.comparingDouble(ClaimGroup::totalWeight)
            .thenComparing(ClaimGroup::claimText, Comparator.reverseOrder()))
        .orElseThrow();
    double winningWeightShare = winner.totalWeight() / totalWeight;
    double averageWinningConfidence = winner.totalWeight() / winner.memberCount();
    return new ConsensusSelection(
        winner.claimText(),
        winningWeightShare * averageWinningConfidence,
        evidence.size());
  }

  private static void validateEvidence(Evidence evidence) {
    if (evidence.getEvidenceId() == null || evidence.getEvidenceId().isBlank()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Accepted evidence has no id");
    }
    if (evidence.getClaim() == null || evidence.getClaim().isBlank()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Accepted evidence has no claim");
    }
    double confidence = evidence.getNormalizedConfidenceScore();
    if (!Double.isFinite(confidence) || confidence < 0 || confidence > 1) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Accepted evidence has an invalid confidence score");
    }
  }

  private ConsensusResult saveConsensus(String analysisId, ConsensusSelection selection) {
    ConsensusResult result = new ConsensusResult();
    result.setConsensusResultId(store.newId("con"));
    result.setAnalysisId(analysisId);
    result.setConsensusClaim(selection.claim());
    result.setConsensusConfidenceScore(selection.confidence());
    result.setEvidenceCount(selection.evidenceCount());
    result.setCreatedAt(Timestamps.now());
    return store.saveConsensus(result);
  }

  private void markReady(Analysis analysis, ConsensusResult result) {
    analysis.setStatus(AnalysisStatus.READY);
    store.saveAnalysis(analysis);
  }

  private static ComputeConsensusResponse toResponse(ConsensusResult result) {
    return new ComputeConsensusResponse(
        result.getConsensusResultId(),
        result.getConsensusClaim(),
        result.getConsensusConfidenceScore(),
        result.getEvidenceCount());
  }

  private static String normalize(String claim) {
    return claim.strip().replaceAll("(?U)\\s+", " ").toLowerCase(Locale.ROOT);
  }

  private record ConsensusSelection(String claim, double confidence, int evidenceCount) {}

  private static final class ClaimGroup {

    private final String originalClaim;
    private double weightSum;
    private int membersAdded;

    private ClaimGroup(String originalClaim) {
      this.originalClaim = originalClaim;
    }

    private void add(double confidence) {
      weightSum += confidence;
      membersAdded++;
    }

    private String claimText() {
      return originalClaim;
    }

    private double totalWeight() {
      return weightSum;
    }

    private int memberCount() {
      return membersAdded;
    }
  }
}
