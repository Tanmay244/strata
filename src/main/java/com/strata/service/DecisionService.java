package com.strata.service;

import com.strata.common.ConflictException;
import com.strata.common.InvalidRequestException;
import com.strata.common.ReceiptTakenException;
import com.strata.common.ResourceNotFoundException;
import com.strata.common.Timestamps;
import com.strata.common.UnprocessableException;
import com.strata.dto.FinalizeDecisionRequest;
import com.strata.dto.FinalizeDecisionResponse;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import com.strata.store.StrataStore;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Business logic for Finalize Decision.
 *
 * <p>AI-assisted; see docs/m2-ai-usage.md. W2 receipts and analysis locking AI-assisted (Claude
 * Code); see docs/ai-usage/tushar-mittal.md.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@Service
public class DecisionService {

  /** Operation name under which Finalize Decision keeps its idempotency receipts. */
  static final String OPERATION = "finalize-decision";

  private final StrataStore store;

  public DecisionService(StrataStore store) {
    this.store = store;
  }

  /**
   * Records the final decision for an analysis from its consensus result and marks the analysis
   * FINALIZED. A repeated requestId returns the original decision.
   */
  public FinalizeDecisionResponse finalizeDecision(
      String clientId,
      String analysisId,
      FinalizeDecisionRequest request) {
    if (request == null) {
      throw new InvalidRequestException("Request body is required");
    }
    if (isBlank(request.getRequestId())) {
      throw new InvalidRequestException("requestId is required");
    }
    if (isBlank(request.getConsensusResultId())) {
      throw new InvalidRequestException("consensusResultId is required");
    }
    Double threshold = request.getMinimumConfidenceThreshold();
    if (threshold != null && (threshold.isNaN() || threshold < 0.0 || threshold > 1.0)) {
      throw new InvalidRequestException("minimumConfidenceThreshold must be between 0 and 1");
    }

    try {
      return store.inAnalysisTransaction(
          analysisId, () -> finalizeLocked(clientId, analysisId, request, threshold));
    } catch (ReceiptTakenException lostRace) {
      // The same requestId committed first for another analysis: answer from that decision.
      FinalDecision recorded = recordedDecision(clientId, request.getRequestId()).orElseThrow();
      requireSameRequest(recorded, analysisId, request);
      return toResponse(recorded, AnalysisStatus.FINALIZED);
    }
  }

  private FinalizeDecisionResponse finalizeLocked(
      String clientId, String analysisId, FinalizeDecisionRequest request, Double threshold) {
    // A replay must be answered before the FINALIZED check, which the first call itself triggers.
    // It must also match the original request, or the client would be told that a different
    // analysis was finalized when it was not.
    FinalDecision recorded = recordedDecision(clientId, request.getRequestId()).orElse(null);
    if (recorded != null) {
      requireSameRequest(recorded, analysisId, request);
      return toResponse(recorded, AnalysisStatus.FINALIZED);
    }

    // Another client's analysis answers exactly like an unknown one.
    Analysis analysis =
        store
            .findAnalysis(analysisId)
            .filter(found -> found.isOwnedBy(clientId))
            .orElseThrow(() -> new ResourceNotFoundException("Analysis not found: " + analysisId));
    // Checked under the analysis lock, so two finalizes with different requestIds cannot both
    // pass it (L5).
    if (analysis.getStatus() == AnalysisStatus.FINALIZED) {
      throw new ConflictException("Analysis is already finalized: " + analysisId);
    }
    ConsensusResult consensus =
        store
            .findConsensusByAnalysis(analysisId)
            .orElseThrow(
                () ->
                    new UnprocessableException(
                        "No consensus result for analysis: " + analysisId));
    if (!consensus.getConsensusResultId().equals(request.getConsensusResultId())) {
      throw new UnprocessableException(
          "consensusResultId does not match the consensus of analysis: " + analysisId);
    }
    if (threshold != null && consensus.getConsensusConfidenceScore() < threshold) {
      throw new UnprocessableException(
          "Consensus confidence "
              + consensus.getConsensusConfidenceScore()
              + " is below the minimum threshold "
              + threshold);
    }
    return toResponse(
        createDecision(clientId, analysis, consensus, request), AnalysisStatus.FINALIZED);
  }

  private FinalDecision createDecision(
      String clientId,
      Analysis analysis,
      ConsensusResult consensus,
      FinalizeDecisionRequest request) {
    FinalDecision decision = new FinalDecision();
    decision.setDecisionId(store.newId("dec"));
    decision.setRequestId(request.getRequestId());
    decision.setAnalysisId(analysis.getAnalysisId());
    decision.setConsensusResultId(consensus.getConsensusResultId());
    decision.setFinalDecision(consensus.getConsensusClaim());
    decision.setMinimumConfidenceThreshold(request.getMinimumConfidenceThreshold());
    decision.setConfidenceScore(consensus.getConsensusConfidenceScore());
    decision.setSupportingEvidenceIds(acceptedEvidenceIds(analysis.getAnalysisId()));
    decision.setFinalizedAt(Timestamps.now());
    // Claim the receipt before saving, so a lost race leaves no decision behind in any store.
    if (!store.saveReceipt(
        clientId, OPERATION, request.getRequestId(), decision.getDecisionId())) {
      throw new ReceiptTakenException(request.getRequestId());
    }
    store.saveDecision(decision);

    analysis.setStatus(AnalysisStatus.FINALIZED);
    store.saveAnalysis(analysis);
    return decision;
  }

  private Optional<FinalDecision> recordedDecision(String clientId, String requestId) {
    return store.findReceipt(clientId, OPERATION, requestId).flatMap(store::findDecision);
  }

  private static void requireSameRequest(
      FinalDecision existing, String analysisId, FinalizeDecisionRequest request) {
    boolean sameRequest =
        Objects.equals(existing.getAnalysisId(), analysisId)
            && Objects.equals(existing.getConsensusResultId(), request.getConsensusResultId())
            && Objects.equals(
                existing.getMinimumConfidenceThreshold(), request.getMinimumConfidenceThreshold());
    if (!sameRequest) {
      throw new ConflictException(
          "requestId "
              + request.getRequestId()
              + " was already used with a different analysis or request body");
    }
  }

  private List<String> acceptedEvidenceIds(String analysisId) {
    return store.findEvidenceByAnalysis(analysisId).stream()
        .filter(item -> item.getAcceptanceStatus() == AcceptanceStatus.ACCEPTED)
        .map(Evidence::getEvidenceId)
        .toList();
  }

  private static FinalizeDecisionResponse toResponse(
      FinalDecision decision, AnalysisStatus status) {
    FinalizeDecisionResponse response = new FinalizeDecisionResponse();
    response.setDecisionId(decision.getDecisionId());
    response.setFinalDecision(decision.getFinalDecision());
    response.setConfidenceScore(decision.getConfidenceScore());
    response.setAnalysisStatus(status);
    response.setSupportingEvidenceIds(decision.getSupportingEvidenceIds());
    return response;
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
