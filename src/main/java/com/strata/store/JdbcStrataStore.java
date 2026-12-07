package com.strata.store;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.strata.common.Timestamps;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Postgres-backed {@link StrataStore}, active when {@code strata.store=postgres} (set by the
 * {@code postgres} profile). The tables come from the Flyway migrations in
 * {@code src/main/resources/db/migration}.
 *
 * <p>Every {@code find*} method returns a fresh object, so a caller must save a record again
 * after changing it. Saves are upserts keyed the same way as {@link InMemoryStore}: analyses and
 * evidence by their own id, consensus results and decisions by analysis id.
 *
 * <p>{@link #inAnalysisTransaction} locks the analysis row with {@code SELECT ... FOR UPDATE} for
 * the whole transaction, so the status check and the writes that depend on it are atomic (L5).
 * Receipts live in {@code idempotency_receipts} and survive restarts (L11).
 *
 * <p>AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@Component
@ConditionalOnProperty(name = "strata.store", havingValue = "postgres")
public class JdbcStrataStore implements StrataStore {

  /** Named SQL parameter for a record's requestId. */
  private static final String REQUEST_ID = "requestId";

  /** Column every record table uses to point at its analysis. */
  private static final String ANALYSIS_ID = "analysis_id";

  private static final TypeReference<Map<String, Object>> METADATA_TYPE = new TypeReference<>() {};
  private static final TypeReference<List<String>> ID_LIST_TYPE = new TypeReference<>() {};

  private final JdbcClient jdbc;
  private final ObjectMapper json;
  private final TransactionTemplate transactions;

  /**
   * Creates a store that runs SQL through {@code jdbc}, encodes JSON columns with a copy of
   * {@code objectMapper}, and groups units of work in transactions from {@code transactionManager}.
   */
  public JdbcStrataStore(
      JdbcClient jdbc, ObjectMapper objectMapper, PlatformTransactionManager transactionManager) {
    this.jdbc = jdbc;
    this.json = objectMapper.copy();
    this.transactions = new TransactionTemplate(transactionManager);
  }

  @Override
  public String newId(String prefix) {
    Long next = jdbc.sql("SELECT nextval('strata_id_seq')").query(Long.class).single();
    return prefix + "-" + next;
  }

  @Override
  public Analysis saveAnalysis(Analysis analysis) {
    jdbc.sql("""
            INSERT INTO analyses (analysis_id, client_id, request_id, topic, description,
                                  minimum_evidence_count, status, created_at)
            VALUES (:id, :owner, :requestId, :topic, :description, :minimum, :status, :createdAt)
            ON CONFLICT (analysis_id) DO UPDATE SET
              client_id = EXCLUDED.client_id,
              request_id = EXCLUDED.request_id,
              topic = EXCLUDED.topic,
              description = EXCLUDED.description,
              minimum_evidence_count = EXCLUDED.minimum_evidence_count,
              status = EXCLUDED.status,
              created_at = EXCLUDED.created_at
            """)
        .param("id", analysis.getAnalysisId())
        .param("owner", analysis.getOwnerClientId())
        .param(REQUEST_ID, analysis.getRequestId())
        .param("topic", analysis.getTopic())
        .param("description", analysis.getDescription())
        .param("minimum", analysis.getMinimumEvidenceCount())
        .param("status", analysis.getStatus().name())
        .param("createdAt", toTimestamp(analysis.getCreatedAt()))
        .update();
    return analysis;
  }

  @Override
  public Optional<Analysis> findAnalysis(String analysisId) {
    return jdbc.sql("SELECT * FROM analyses WHERE analysis_id = :id")
        .param("id", analysisId)
        .query(this::toAnalysis)
        .optional();
  }

  @Override
  public Evidence saveEvidence(Evidence item) {
    jdbc.sql("""
            INSERT INTO evidence (evidence_id, analysis_id, request_id, source_id, claim,
                                  evidence_type, confidence_score, normalized_confidence_score,
                                  metadata, submitted_at, acceptance_status)
            VALUES (:id, :analysisId, :requestId, :sourceId, :claim, :evidenceType, :confidence,
                    :normalized, CAST(:metadata AS json), :submittedAt, :acceptance)
            ON CONFLICT (evidence_id) DO UPDATE SET
              analysis_id = EXCLUDED.analysis_id,
              request_id = EXCLUDED.request_id,
              source_id = EXCLUDED.source_id,
              claim = EXCLUDED.claim,
              evidence_type = EXCLUDED.evidence_type,
              confidence_score = EXCLUDED.confidence_score,
              normalized_confidence_score = EXCLUDED.normalized_confidence_score,
              metadata = EXCLUDED.metadata,
              submitted_at = EXCLUDED.submitted_at,
              acceptance_status = EXCLUDED.acceptance_status
            """)
        .param("id", item.getEvidenceId())
        .param("analysisId", item.getAnalysisId())
        .param(REQUEST_ID, item.getRequestId())
        .param("sourceId", item.getSourceId())
        .param("claim", item.getClaim())
        .param("evidenceType", item.getEvidenceType())
        .param("confidence", item.getConfidenceScore())
        .param("normalized", item.getNormalizedConfidenceScore())
        .param("metadata", writeJson(item.getMetadata()))
        .param("submittedAt", toTimestamp(item.getSubmittedAt()))
        .param("acceptance", item.getAcceptanceStatus().name())
        .update();
    return item;
  }

  @Override
  public List<Evidence> findEvidenceByAnalysis(String analysisId) {
    return jdbc.sql("SELECT * FROM evidence WHERE analysis_id = :id")
        .param("id", analysisId)
        .query(this::toEvidence)
        .list();
  }

  @Override
  public ConsensusResult saveConsensus(ConsensusResult result) {
    jdbc.sql("""
            INSERT INTO consensus_results (consensus_result_id, analysis_id, consensus_claim,
                                           consensus_confidence_score, evidence_count, created_at)
            VALUES (:id, :analysisId, :claim, :confidence, :count, :createdAt)
            ON CONFLICT (analysis_id) DO UPDATE SET
              consensus_result_id = EXCLUDED.consensus_result_id,
              consensus_claim = EXCLUDED.consensus_claim,
              consensus_confidence_score = EXCLUDED.consensus_confidence_score,
              evidence_count = EXCLUDED.evidence_count,
              created_at = EXCLUDED.created_at
            """)
        .param("id", result.getConsensusResultId())
        .param("analysisId", result.getAnalysisId())
        .param("claim", result.getConsensusClaim())
        .param("confidence", result.getConsensusConfidenceScore())
        .param("count", result.getEvidenceCount())
        .param("createdAt", toTimestamp(result.getCreatedAt()))
        .update();
    return result;
  }

  @Override
  public Optional<ConsensusResult> findConsensusByAnalysis(String analysisId) {
    return jdbc.sql("SELECT * FROM consensus_results WHERE analysis_id = :id")
        .param("id", analysisId)
        .query(this::toConsensus)
        .optional();
  }

  @Override
  public FinalDecision saveDecision(FinalDecision decision) {
    jdbc.sql("""
            INSERT INTO final_decisions (decision_id, analysis_id, request_id, consensus_result_id,
                                         final_decision, minimum_confidence_threshold,
                                         confidence_score, supporting_evidence_ids, finalized_at)
            VALUES (:id, :analysisId, :requestId, :consensusId, :decision, :threshold,
                    :confidence, CAST(:supporting AS json), :finalizedAt)
            ON CONFLICT (analysis_id) DO UPDATE SET
              decision_id = EXCLUDED.decision_id,
              request_id = EXCLUDED.request_id,
              consensus_result_id = EXCLUDED.consensus_result_id,
              final_decision = EXCLUDED.final_decision,
              minimum_confidence_threshold = EXCLUDED.minimum_confidence_threshold,
              confidence_score = EXCLUDED.confidence_score,
              supporting_evidence_ids = EXCLUDED.supporting_evidence_ids,
              finalized_at = EXCLUDED.finalized_at
            """)
        .param("id", decision.getDecisionId())
        .param("analysisId", decision.getAnalysisId())
        .param(REQUEST_ID, decision.getRequestId())
        .param("consensusId", decision.getConsensusResultId())
        .param("decision", decision.getFinalDecision())
        .param("threshold", decision.getMinimumConfidenceThreshold())
        .param("confidence", decision.getConfidenceScore())
        .param("supporting", writeJson(decision.getSupportingEvidenceIds()))
        .param("finalizedAt", toTimestamp(decision.getFinalizedAt()))
        .update();
    return decision;
  }

  @Override
  public Optional<FinalDecision> findDecisionByAnalysis(String analysisId) {
    return jdbc.sql("SELECT * FROM final_decisions WHERE analysis_id = :id")
        .param("id", analysisId)
        .query(this::toDecision)
        .optional();
  }

  @Override
  public Optional<Evidence> findEvidence(String evidenceId) {
    return jdbc.sql("SELECT * FROM evidence WHERE evidence_id = :id")
        .param("id", evidenceId)
        .query(this::toEvidence)
        .optional();
  }

  @Override
  public Optional<FinalDecision> findDecision(String decisionId) {
    return jdbc.sql("SELECT * FROM final_decisions WHERE decision_id = :id")
        .param("id", decisionId)
        .query(this::toDecision)
        .optional();
  }

  @Override
  public Optional<String> findReceipt(String clientId, String operation, String requestId) {
    return jdbc.sql("""
            SELECT record_id FROM idempotency_receipts
            WHERE client_id = :client AND operation = :operation AND request_id = :requestId
            """)
        .param("client", clientId)
        .param("operation", operation)
        .param(REQUEST_ID, requestId)
        .query(String.class)
        .optional();
  }

  @Override
  public boolean saveReceipt(
      String clientId, String operation, String requestId, String recordId) {
    int inserted = jdbc.sql("""
            INSERT INTO idempotency_receipts (client_id, operation, request_id, record_id,
                                              created_at)
            VALUES (:client, :operation, :requestId, :recordId, :createdAt)
            ON CONFLICT DO NOTHING
            """)
        .param("client", clientId)
        .param("operation", operation)
        .param(REQUEST_ID, requestId)
        .param("recordId", recordId)
        .param("createdAt", toTimestamp(Timestamps.now()))
        .update();
    return inserted == 1;
  }

  @Override
  public int purgeReceiptsBefore(Instant cutoff) {
    return jdbc.sql("DELETE FROM idempotency_receipts WHERE created_at < :cutoff")
        .param("cutoff", toTimestamp(cutoff))
        .update();
  }

  @Override
  public <T> T inTransaction(Supplier<T> work) {
    return transactions.execute(status -> work.get());
  }

  @Override
  public <T> T inAnalysisTransaction(String analysisId, Supplier<T> work) {
    return transactions.execute(status -> {
      // Holds the row lock until commit or rollback. No row: nothing to lock, work reports it.
      jdbc.sql("SELECT analysis_id FROM analyses WHERE analysis_id = :id FOR UPDATE")
          .param("id", analysisId)
          .query(String.class)
          .optional();
      return work.get();
    });
  }

  private Analysis toAnalysis(ResultSet row, int rowNumber) throws SQLException {
    Analysis analysis = new Analysis();
    analysis.setAnalysisId(row.getString(ANALYSIS_ID));
    analysis.setOwnerClientId(row.getString("client_id"));
    analysis.setRequestId(row.getString("request_id"));
    analysis.setTopic(row.getString("topic"));
    analysis.setDescription(row.getString("description"));
    analysis.setMinimumEvidenceCount(row.getInt("minimum_evidence_count"));
    analysis.setStatus(AnalysisStatus.valueOf(row.getString("status")));
    analysis.setCreatedAt(toInstant(row, "created_at"));
    return analysis;
  }

  private Evidence toEvidence(ResultSet row, int rowNumber) throws SQLException {
    Evidence item = new Evidence();
    item.setEvidenceId(row.getString("evidence_id"));
    item.setAnalysisId(row.getString(ANALYSIS_ID));
    item.setRequestId(row.getString("request_id"));
    item.setSourceId(row.getString("source_id"));
    item.setClaim(row.getString("claim"));
    item.setEvidenceType(row.getString("evidence_type"));
    item.setConfidenceScore(row.getDouble("confidence_score"));
    item.setNormalizedConfidenceScore(row.getDouble("normalized_confidence_score"));
    item.setMetadata(readJson(row.getString("metadata"), METADATA_TYPE));
    item.setSubmittedAt(toInstant(row, "submitted_at"));
    item.setAcceptanceStatus(AcceptanceStatus.valueOf(row.getString("acceptance_status")));
    return item;
  }

  private ConsensusResult toConsensus(ResultSet row, int rowNumber) throws SQLException {
    ConsensusResult result = new ConsensusResult();
    result.setConsensusResultId(row.getString("consensus_result_id"));
    result.setAnalysisId(row.getString(ANALYSIS_ID));
    result.setConsensusClaim(row.getString("consensus_claim"));
    result.setConsensusConfidenceScore(row.getDouble("consensus_confidence_score"));
    result.setEvidenceCount(row.getInt("evidence_count"));
    result.setCreatedAt(toInstant(row, "created_at"));
    return result;
  }

  private FinalDecision toDecision(ResultSet row, int rowNumber) throws SQLException {
    FinalDecision decision = new FinalDecision();
    decision.setDecisionId(row.getString("decision_id"));
    decision.setAnalysisId(row.getString(ANALYSIS_ID));
    decision.setRequestId(row.getString("request_id"));
    decision.setConsensusResultId(row.getString("consensus_result_id"));
    decision.setFinalDecision(row.getString("final_decision"));
    decision.setMinimumConfidenceThreshold(
        row.getObject("minimum_confidence_threshold", Double.class));
    decision.setConfidenceScore(row.getDouble("confidence_score"));
    decision.setSupportingEvidenceIds(
        readJson(row.getString("supporting_evidence_ids"), ID_LIST_TYPE));
    decision.setFinalizedAt(toInstant(row, "finalized_at"));
    return decision;
  }

  private static OffsetDateTime toTimestamp(Instant instant) {
    return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
  }

  private static Instant toInstant(ResultSet row, String column) throws SQLException {
    return row.getObject(column, OffsetDateTime.class).toInstant();
  }

  private String writeJson(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Could not encode a JSON column", ex);
    }
  }

  private <T> T readJson(String value, TypeReference<T> type) {
    try {
      return json.readValue(value, type);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Could not decode a JSON column", ex);
    }
  }
}
