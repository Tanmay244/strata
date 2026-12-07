package com.strata.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.strata.common.ReceiptTakenException;
import com.strata.common.Timestamps;
import com.strata.dto.SubmitEvidenceRequest;
import com.strata.dto.SubmitEvidenceResponse;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.Evidence;
import com.strata.store.StrataStore;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Business logic for Submit Evidence. AI-generated (Codex). W2 receipts and analysis locking
 * AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@Service
public class EvidenceService {

  // AI-generated (Codex): Submit Evidence size limits.
  private static final int MAX_ID_LENGTH = 128;
  private static final int MAX_CLAIM_LENGTH = 4096;
  private static final int MAX_EVIDENCE_TYPE_LENGTH = 64;
  private static final int MAX_METADATA_BYTES = 8192;

  /** Operation name under which Submit Evidence keeps its idempotency receipts. */
  static final String OPERATION = "submit-evidence";

  private final StrataStore store;
  private final ObjectMapper objectMapper;

  /** Creates a service that stores evidence in {@code store} using a private mapper copy. */
  public EvidenceService(StrataStore store, ObjectMapper objectMapper) {
    this.store = store;
    // Copy so this service does not share a mutable mapper instance with callers.
    this.objectMapper = objectMapper.copy();
  }

  /**
   * Validates and stores evidence. The status check, the duplicate check and the save run as one
   * unit under the analysis lock, so evidence cannot slip in after consensus starts (L5) and two
   * request IDs cannot both insert identical evidence. Failed requests never reserve a request ID.
   */
  public SubmitEvidenceResponse submitEvidence(
      String clientId, String analysisId, SubmitEvidenceRequest request) {
    String targetId = requiredText(analysisId, "analysisId", MAX_ID_LENGTH);
    if (request == null) {
      throw badRequest("Request body is required");
    }
    Evidence candidate = normalize(targetId, request);
    try {
      return store.inAnalysisTransaction(
          targetId, () -> submitLocked(clientId, targetId, candidate));
    } catch (ReceiptTakenException lostRace) {
      // The same requestId committed first for another analysis: answer from that record.
      return replay(
          recordedEvidence(clientId, candidate.getRequestId()).orElseThrow(), candidate);
    }
  }

  private SubmitEvidenceResponse submitLocked(
      String clientId, String targetId, Evidence candidate) {
    Evidence recorded = recordedEvidence(clientId, candidate.getRequestId()).orElse(null);
    if (recorded != null) {
      // A successful retry remains valid after the analysis stops accepting new evidence.
      return replay(recorded, candidate);
    }
    // Another client's analysis answers exactly like an unknown one.
    Analysis analysis = store.findAnalysis(targetId)
        .filter(found -> found.isOwnedBy(clientId))
        .orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Analysis does not exist"));
    if (analysis.getStatus() != AnalysisStatus.OPEN) {
      throw conflict("Analysis is no longer accepting evidence");
    }
    for (Evidence item : store.findEvidenceByAnalysis(targetId)) {
      if (sameSubmission(item, candidate)) {
        throw conflict("Exact evidence submission already exists; retry its original requestId");
      }
    }
    candidate.setEvidenceId(store.newId("ev"));
    candidate.setSubmittedAt(Timestamps.now());
    candidate.setAcceptanceStatus(AcceptanceStatus.ACCEPTED);
    // Claim the receipt before saving, so a lost race leaves no evidence behind in any store.
    if (!store.saveReceipt(
        clientId, OPERATION, candidate.getRequestId(), candidate.getEvidenceId())) {
      throw new ReceiptTakenException(candidate.getRequestId());
    }
    return receipt(store.saveEvidence(candidate));
  }

  private SubmitEvidenceResponse replay(Evidence recorded, Evidence candidate) {
    if (!sameSubmission(recorded, candidate)) {
      throw conflict("requestId has already been used with incompatible parameters");
    }
    return receipt(recorded);
  }

  private Optional<Evidence> recordedEvidence(String clientId, String requestId) {
    return store.findReceipt(clientId, OPERATION, requestId).flatMap(store::findEvidence);
  }

  private Evidence normalize(String analysisId, SubmitEvidenceRequest request) {
    Evidence candidate = new Evidence();
    candidate.setAnalysisId(analysisId);
    candidate.setRequestId(requiredText(request.getRequestId(), "requestId", MAX_ID_LENGTH));
    candidate.setSourceId(requiredText(request.getSourceId(), "sourceId", MAX_ID_LENGTH));
    candidate.setClaim(requiredText(request.getClaim(), "claim", MAX_CLAIM_LENGTH)
        .replaceAll("\\s+", " "));
    candidate.setEvidenceType(
        requiredText(request.getEvidenceType(), "evidenceType", MAX_EVIDENCE_TYPE_LENGTH));
    Double confidence = request.getConfidenceScore();
    if (confidence == null || !Double.isFinite(confidence) || confidence < 0 || confidence > 1) {
      throw badRequest("confidenceScore must be a finite number in [0, 1]");
    }
    candidate.setConfidenceScore(confidence);
    // The input already uses the internal [0, 1] scale; canonicalize negative zero only.
    candidate.setNormalizedConfidenceScore(confidence == 0 ? 0 : confidence);
    candidate.setMetadata(normalizeMetadata(request.getMetadata()));
    return candidate;
  }

  // AI-generated (Codex)
  private Map<String, Object> normalizeMetadata(Map<String, Object> input) {
    if (input == null) {
      return Map.of();
    }
    Map<String, Object> metadata = objectMapper.convertValue(input, new TypeReference<>() {});
    try {
      int size = objectMapper.writer().without(SerializationFeature.INDENT_OUTPUT)
          .writeValueAsBytes(metadata).length;
      if (size > MAX_METADATA_BYTES) {
        throw badRequest("metadata must be at most " + MAX_METADATA_BYTES + " UTF-8 JSON bytes");
      }
    } catch (JsonProcessingException ex) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "metadata must be a JSON object", ex);
    }
    return metadata;
  }

  // AI-generated (Codex): validate length before stripping whitespace.
  private static String requiredText(String value, String field, int maxLength) {
    if (value != null && value.length() > maxLength) {
      throw badRequest(field + " must be at most " + maxLength + " UTF-16 code units");
    }
    if (value == null || value.isBlank()) {
      throw badRequest(field + " is required and must not be blank");
    }
    return value.strip();
  }

  private static boolean sameSubmission(Evidence first, Evidence second) {
    return Objects.equals(first.getAnalysisId(), second.getAnalysisId())
        && Objects.equals(first.getSourceId(), second.getSourceId())
        && Objects.equals(first.getClaim(), second.getClaim())
        && Objects.equals(first.getEvidenceType(), second.getEvidenceType())
        && Double.compare(first.getNormalizedConfidenceScore(),
            second.getNormalizedConfidenceScore()) == 0
        && Objects.equals(first.getMetadata(), second.getMetadata());
  }

  private static SubmitEvidenceResponse receipt(Evidence item) {
    return new SubmitEvidenceResponse(item.getEvidenceId(), item.getNormalizedConfidenceScore(),
        item.getSubmittedAt(), item.getAcceptanceStatus());
  }

  private static ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private static ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }
}
