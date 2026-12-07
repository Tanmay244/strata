package com.strata.service;

import com.strata.common.ConflictException;
import com.strata.common.InvalidRequestException;
import com.strata.common.ReceiptTakenException;
import com.strata.common.Timestamps;
import com.strata.dto.CreateAnalysisRequest;
import com.strata.dto.CreateAnalysisResponse;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.store.StrataStore;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Business logic for Create Analysis.
 *
 * <p>Idempotency receipts live in the store, so a replay works after a restart on Postgres. The
 * receipt is claimed in the same transaction that saves the analysis.
 *
 * <p>AI-assisted; see docs/m2-ai-usage.md. W2 receipts AI-assisted (Claude Code); see
 * docs/ai-usage/tushar-mittal.md.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@Service
public class AnalysisService {

  static final int DEFAULT_MINIMUM_EVIDENCE_COUNT = 1;

  /** Smallest allowed minimumEvidenceCount: consensus needs at least one piece of evidence. */
  static final int MINIMUM_ALLOWED_EVIDENCE_COUNT = 1;

  /** Operation name under which Create Analysis keeps its idempotency receipts. */
  static final String OPERATION = "create-analysis";

  private final StrataStore store;

  public AnalysisService(StrataStore store) {
    this.store = store;
  }

  /**
   * Creates an analysis in OPEN status. A repeated requestId returns the original analysis, with
   * the response flagged as replayed.
   */
  public CreateAnalysisResponse createAnalysis(String clientId, CreateAnalysisRequest request) {
    if (request == null) {
      throw new InvalidRequestException("Request body is required");
    }
    if (isBlank(request.getRequestId())) {
      throw new InvalidRequestException("requestId is required");
    }
    if (isBlank(request.getTopic())) {
      throw new InvalidRequestException("topic is required");
    }
    Integer requested = request.getMinimumEvidenceCount();
    if (requested != null && requested < MINIMUM_ALLOWED_EVIDENCE_COUNT) {
      throw new InvalidRequestException(
          "minimumEvidenceCount must be at least " + MINIMUM_ALLOWED_EVIDENCE_COUNT);
    }
    int minimumEvidenceCount = requested == null ? DEFAULT_MINIMUM_EVIDENCE_COUNT : requested;

    Analysis recorded = recordedAnalysis(clientId, request.getRequestId()).orElse(null);
    if (recorded != null) {
      return replay(recorded, request, minimumEvidenceCount);
    }
    try {
      Analysis created =
          store.inTransaction(() -> create(clientId, request, minimumEvidenceCount));
      return toResponse(created, false);
    } catch (ReceiptTakenException lostRace) {
      // A concurrent request with this requestId committed first: answer from its record.
      return replay(
          recordedAnalysis(clientId, request.getRequestId()).orElseThrow(),
          request,
          minimumEvidenceCount);
    }
  }

  /** Creates the analysis and claims its receipt in one store transaction. */
  private Analysis create(
      String clientId, CreateAnalysisRequest request, int minimumEvidenceCount) {
    Analysis fresh = new Analysis();
    fresh.setAnalysisId(store.newId("ana"));
    fresh.setOwnerClientId(clientId);
    fresh.setRequestId(request.getRequestId());
    fresh.setTopic(request.getTopic());
    fresh.setDescription(request.getDescription());
    fresh.setMinimumEvidenceCount(minimumEvidenceCount);
    fresh.setStatus(AnalysisStatus.OPEN);
    fresh.setCreatedAt(Timestamps.now());
    // Claim the receipt before saving, so a lost race leaves no analysis behind in any store.
    if (!store.saveReceipt(
        clientId, OPERATION, request.getRequestId(), fresh.getAnalysisId())) {
      throw new ReceiptTakenException(request.getRequestId());
    }
    return store.saveAnalysis(fresh);
  }

  /**
   * Answers a repeated requestId. It must carry the same body; otherwise the client would believe
   * a different analysis was created when it was not.
   */
  private CreateAnalysisResponse replay(
      Analysis recorded, CreateAnalysisRequest request, int minimumEvidenceCount) {
    if (!isSameRequest(recorded, request, minimumEvidenceCount)) {
      throw new ConflictException(
          "requestId "
              + request.getRequestId()
              + " was already used with a different request body");
    }
    return toResponse(recorded, true);
  }

  private Optional<Analysis> recordedAnalysis(String clientId, String requestId) {
    return store.findReceipt(clientId, OPERATION, requestId).flatMap(store::findAnalysis);
  }

  private static CreateAnalysisResponse toResponse(Analysis analysis, boolean replayed) {
    CreateAnalysisResponse response = new CreateAnalysisResponse();
    response.setAnalysisId(analysis.getAnalysisId());
    response.setStatus(analysis.getStatus());
    response.setCreatedAt(analysis.getCreatedAt());
    response.setMinimumEvidenceCount(analysis.getMinimumEvidenceCount());
    response.setReplayed(replayed);
    return response;
  }

  private static boolean isSameRequest(
      Analysis existing, CreateAnalysisRequest request, int effectiveMinimumEvidenceCount) {
    return Objects.equals(existing.getTopic(), request.getTopic())
        && Objects.equals(existing.getDescription(), request.getDescription())
        && existing.getMinimumEvidenceCount() == effectiveMinimumEvidenceCount;
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
