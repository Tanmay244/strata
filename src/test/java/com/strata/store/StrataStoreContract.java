package com.strata.store;

import static com.strata.TestClients.OTHER;
import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.common.Timestamps;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Behavior every {@link StrataStore} must share. Each implementation gets a subclass that supplies
 * an empty store, so the in-memory double and the Postgres store are held to the same contract.
 * Partitions: docs/partitions/units/StrataStore.md and
 * docs/partitions/units/IdempotencyReceipts.md.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
abstract class StrataStoreContract {

  protected StrataStore store;

  /** Returns a store with no records in it. */
  protected abstract StrataStore emptyStore();

  @BeforeEach
  void createStore() {
    store = emptyStore();
  }

  @Test
  @DisplayName("ST1 | New ids are unique across prefixes and carry their prefix")
  void newIdsAreUniqueAndCarryTheirPrefix() {
    String first = store.newId("ana");
    String second = store.newId("ev");

    assertTrue(first.startsWith("ana-"));
    assertTrue(second.startsWith("ev-"));
    assertNotEquals(first.substring(4), second.substring(3));
  }

  @Test
  @DisplayName("ST2 | A saved analysis round-trips every field")
  void savedAnalysisRoundTripsEveryField() {
    Analysis saved = store.saveAnalysis(analysis(store.newId("ana")));

    Analysis found = store.findAnalysis(saved.getAnalysisId()).orElseThrow();

    assertEquals(saved.getAnalysisId(), found.getAnalysisId());
    assertEquals("req-1", found.getRequestId());
    assertEquals("Deploy v2.0?", found.getTopic());
    assertEquals("release decision", found.getDescription());
    assertEquals(2, found.getMinimumEvidenceCount());
    assertEquals(AnalysisStatus.OPEN, found.getStatus());
    assertEquals(saved.getCreatedAt(), found.getCreatedAt());
  }

  @Test
  @DisplayName("ST3 | Saving an analysis with a known id replaces it")
  void savingAnAnalysisAgainReplacesIt() {
    Analysis analysis = store.saveAnalysis(analysis(store.newId("ana")));

    analysis.setStatus(AnalysisStatus.READY);
    store.saveAnalysis(analysis);

    assertEquals(
        AnalysisStatus.READY,
        store.findAnalysis(analysis.getAnalysisId()).orElseThrow().getStatus());
  }

  @Test
  @DisplayName("ST4 | A missing description stays null")
  void analysisWithoutDescriptionKeepsNull() {
    Analysis analysis = analysis(store.newId("ana"));
    analysis.setDescription(null);
    store.saveAnalysis(analysis);

    assertNull(store.findAnalysis(analysis.getAnalysisId()).orElseThrow().getDescription());
  }

  @Test
  @DisplayName("ST5 | An unknown analysis id is empty")
  void unknownAnalysisIsEmpty() {
    assertTrue(store.findAnalysis("ana-404").isEmpty());
  }

  @Test
  @DisplayName("ST6 | Saved evidence round-trips every field, including nested metadata")
  void savedEvidenceRoundTripsEveryField() {
    String analysisId = savedAnalysisId();
    Evidence saved = store.saveEvidence(evidence(store.newId("ev"), analysisId));

    Evidence found = store.findEvidenceByAnalysis(analysisId).get(0);

    assertEquals(saved.getEvidenceId(), found.getEvidenceId());
    assertEquals(analysisId, found.getAnalysisId());
    assertEquals("ev-req-1", found.getRequestId());
    assertEquals("agent-a", found.getSourceId());
    assertEquals("APPROVE", found.getClaim());
    assertEquals("review", found.getEvidenceType());
    assertEquals(0.9, found.getConfidenceScore());
    assertEquals(0.9, found.getNormalizedConfidenceScore());
    assertEquals(Map.of("checks", List.of("security", "tests"), "build", 42),
        found.getMetadata());
    assertEquals(saved.getSubmittedAt(), found.getSubmittedAt());
    assertEquals(AcceptanceStatus.ACCEPTED, found.getAcceptanceStatus());
  }

  @Test
  @DisplayName("ST9 | Evidence is grouped by analysis; none for an unknown analysis")
  void evidenceIsGroupedByAnalysis() {
    String first = savedAnalysisId();
    String second = savedAnalysisId();
    store.saveEvidence(evidence(store.newId("ev"), first));
    store.saveEvidence(evidence(store.newId("ev"), first));
    store.saveEvidence(evidence(store.newId("ev"), second));

    assertEquals(2, store.findEvidenceByAnalysis(first).size());
    assertEquals(1, store.findEvidenceByAnalysis(second).size());
    assertTrue(store.findEvidenceByAnalysis("ana-404").isEmpty());
  }

  @Test
  @DisplayName("ST7 | Saving evidence with a known id replaces it")
  void savingEvidenceAgainReplacesIt() {
    String analysisId = savedAnalysisId();
    Evidence item = store.saveEvidence(evidence(store.newId("ev"), analysisId));

    item.setAcceptanceStatus(AcceptanceStatus.REJECTED);
    store.saveEvidence(item);

    List<Evidence> found = store.findEvidenceByAnalysis(analysisId);
    assertEquals(1, found.size());
    assertEquals(AcceptanceStatus.REJECTED, found.get(0).getAcceptanceStatus());
  }

  @Test
  @DisplayName("ST8 | Evidence saved again under another analysis moves between groups")
  void evidenceSavedUnderAnotherAnalysisMovesGroups() {
    String first = savedAnalysisId();
    String second = savedAnalysisId();
    Evidence item = store.saveEvidence(evidence(store.newId("ev"), first));

    item.setAnalysisId(second);
    store.saveEvidence(item);

    assertTrue(store.findEvidenceByAnalysis(first).isEmpty());
    assertEquals(1, store.findEvidenceByAnalysis(second).size());
  }

  @Test
  @DisplayName("ST11 | Consensus round-trips and a second one replaces the first")
  void consensusRoundTripsAndIsReplacedPerAnalysis() {
    String analysisId = savedAnalysisId();
    ConsensusResult first = store.saveConsensus(consensus(store.newId("con"), analysisId, 0.6));
    ConsensusResult second = store.saveConsensus(consensus(store.newId("con"), analysisId, 0.8));

    ConsensusResult found = store.findConsensusByAnalysis(analysisId).orElseThrow();

    assertNotEquals(first.getConsensusResultId(), found.getConsensusResultId());
    assertEquals(second.getConsensusResultId(), found.getConsensusResultId());
    assertEquals("APPROVE", found.getConsensusClaim());
    assertEquals(0.8, found.getConsensusConfidenceScore());
    assertEquals(3, found.getEvidenceCount());
    assertEquals(second.getCreatedAt(), found.getCreatedAt());
  }

  @Test
  @DisplayName("ST12 | An analysis without consensus has none")
  void unknownConsensusIsEmpty() {
    assertTrue(store.findConsensusByAnalysis(savedAnalysisId()).isEmpty());
  }

  @Test
  @DisplayName("ST13 | A decision round-trips every field")
  void decisionRoundTripsEveryField() {
    String analysisId = savedAnalysisId();
    String consensusId = store.saveConsensus(
        consensus(store.newId("con"), analysisId, 0.8)).getConsensusResultId();
    FinalDecision saved = store.saveDecision(decision(analysisId, consensusId, 0.5));

    FinalDecision found = store.findDecisionByAnalysis(analysisId).orElseThrow();

    assertEquals(saved.getDecisionId(), found.getDecisionId());
    assertEquals("dec-req-1", found.getRequestId());
    assertEquals(analysisId, found.getAnalysisId());
    assertEquals(consensusId, found.getConsensusResultId());
    assertEquals("APPROVE", found.getFinalDecision());
    assertEquals(0.5, found.getMinimumConfidenceThreshold());
    assertEquals(0.8, found.getConfidenceScore());
    assertEquals(List.of("ev-2", "ev-3"), found.getSupportingEvidenceIds());
    assertEquals(saved.getFinalizedAt(), found.getFinalizedAt());
  }

  @Test
  @DisplayName("ST14 | A missing threshold stays null")
  void decisionWithoutThresholdKeepsNull() {
    String analysisId = savedAnalysisId();
    String consensusId = store.saveConsensus(
        consensus(store.newId("con"), analysisId, 0.8)).getConsensusResultId();
    store.saveDecision(decision(analysisId, consensusId, null));

    assertNull(
        store.findDecisionByAnalysis(analysisId).orElseThrow().getMinimumConfidenceThreshold());
  }

  @Test
  @DisplayName("ST16 | An analysis without a decision has none")
  void unknownDecisionIsEmpty() {
    assertTrue(store.findDecisionByAnalysis(savedAnalysisId()).isEmpty());
  }

  @Test
  @DisplayName("ST10 | Evidence is found by its id; an unknown id is empty")
  void evidenceIsFoundByItsOwnId() {
    Evidence saved = store.saveEvidence(evidence(store.newId("ev"), savedAnalysisId()));

    assertEquals(saved.getClaim(), store.findEvidence(saved.getEvidenceId()).orElseThrow()
        .getClaim());
    assertTrue(store.findEvidence("ev-404").isEmpty());
  }

  @Test
  @DisplayName("ST15 | A second decision replaces the first, also for lookup by id")
  void savingDecisionAgainReplacesItAndItsIdLookup() {
    String analysisId = savedAnalysisId();
    String consensusId = store.saveConsensus(
        consensus(store.newId("con"), analysisId, 0.8)).getConsensusResultId();
    FinalDecision first = store.saveDecision(decision(analysisId, consensusId, null));
    FinalDecision second = store.saveDecision(decision(analysisId, consensusId, 0.5));

    assertEquals(second.getDecisionId(),
        store.findDecisionByAnalysis(analysisId).orElseThrow().getDecisionId());
    assertEquals(0.5, store.findDecision(second.getDecisionId()).orElseThrow()
        .getMinimumConfidenceThreshold());
    assertTrue(store.findDecision(first.getDecisionId()).isEmpty());
  }

  @Test
  @DisplayName("IR1, IR4 | A receipt is found by operation and requestId; others are empty")
  void receiptIsFoundByOperationAndRequestId() {
    assertTrue(store.saveReceipt(OWNER, "create-analysis", "req-1", "ana-1"));

    assertEquals("ana-1", store.findReceipt(OWNER, "create-analysis", "req-1").orElseThrow());
    assertTrue(store.findReceipt(OWNER, "create-analysis", "req-2").isEmpty());
    assertTrue(store.findReceipt(OWNER, "submit-evidence", "req-1").isEmpty());
  }

  // AI-generated (Claude Code): S7 from docs/design/0002-per-client-scoping.md.
  @Test
  void receiptsOfDifferentClientsAreIndependent() {
    assertTrue(store.saveReceipt(OWNER, "create-analysis", "req-1", "ana-1"));
    assertTrue(store.saveReceipt(OTHER, "create-analysis", "req-1", "ana-2"));

    assertEquals("ana-1", store.findReceipt(OWNER, "create-analysis", "req-1").orElseThrow());
    assertEquals("ana-2", store.findReceipt(OTHER, "create-analysis", "req-1").orElseThrow());
    assertTrue(store.findReceipt("cli-third", "create-analysis", "req-1").isEmpty());
  }

  @Test
  @DisplayName("IR2 | A second receipt for the same request is refused")
  void secondReceiptForTheSameRequestIsRefusedAndKeepsTheFirst() {
    assertTrue(store.saveReceipt(OWNER, "create-analysis", "req-1", "ana-1"));

    assertFalse(store.saveReceipt(OWNER, "create-analysis", "req-1", "ana-2"));
    assertEquals("ana-1", store.findReceipt(OWNER, "create-analysis", "req-1").orElseThrow());
  }

  @Test
  @DisplayName("IR3 | The same requestId is independent per operation")
  void sameRequestIdIsIndependentPerOperation() {
    assertTrue(store.saveReceipt(OWNER, "create-analysis", "req-1", "ana-1"));
    assertTrue(store.saveReceipt(OWNER, "submit-evidence", "req-1", "ev-2"));

    assertEquals("ev-2", store.findReceipt(OWNER, "submit-evidence", "req-1").orElseThrow());
  }

  @Test
  @DisplayName("IR5, IR6 | Receipts before the cutoff are deleted, later ones kept")
  void receiptsCreatedBeforeTheCutoffAreDeleted() {
    store.saveReceipt(OWNER, "create-analysis", "req-1", "ana-1");
    store.saveReceipt(OWNER, "create-analysis", "req-2", "ana-2");

    assertEquals(0, store.purgeReceiptsBefore(Instant.now().minus(Duration.ofHours(1))));
    assertEquals(2, store.purgeReceiptsBefore(Instant.now().plus(Duration.ofHours(1))));
    assertTrue(store.findReceipt(OWNER, "create-analysis", "req-1").isEmpty());
  }

  @Test
  @DisplayName("ST17 | Units of work return their result, also for an unknown analysis")
  void transactionsReturnTheirWorkResult() {
    String analysisId = savedAnalysisId();

    assertEquals("done", store.inTransaction(() -> "done"));
    assertEquals(analysisId, store.inAnalysisTransaction(analysisId,
        () -> store.findAnalysis(analysisId).orElseThrow().getAnalysisId()));
    assertEquals("none", store.inAnalysisTransaction("ana-404", () -> "none"));
  }

  private String savedAnalysisId() {
    return store.saveAnalysis(analysis(store.newId("ana"))).getAnalysisId();
  }

  private static Analysis analysis(String id) {
    Analysis analysis = new Analysis();
    analysis.setAnalysisId(id);
    analysis.setRequestId("req-1");
    analysis.setTopic("Deploy v2.0?");
    analysis.setDescription("release decision");
    analysis.setMinimumEvidenceCount(2);
    analysis.setStatus(AnalysisStatus.OPEN);
    analysis.setCreatedAt(Timestamps.now());
    return analysis;
  }

  private static Evidence evidence(String id, String analysisId) {
    Evidence item = new Evidence();
    item.setEvidenceId(id);
    item.setAnalysisId(analysisId);
    item.setRequestId("ev-req-1");
    item.setSourceId("agent-a");
    item.setClaim("APPROVE");
    item.setEvidenceType("review");
    item.setConfidenceScore(0.9);
    item.setNormalizedConfidenceScore(0.9);
    item.setMetadata(Map.of("checks", List.of("security", "tests"), "build", 42));
    item.setSubmittedAt(Timestamps.now());
    item.setAcceptanceStatus(AcceptanceStatus.ACCEPTED);
    return item;
  }

  private static ConsensusResult consensus(String id, String analysisId, double confidence) {
    ConsensusResult result = new ConsensusResult();
    result.setConsensusResultId(id);
    result.setAnalysisId(analysisId);
    result.setConsensusClaim("APPROVE");
    result.setConsensusConfidenceScore(confidence);
    result.setEvidenceCount(3);
    result.setCreatedAt(Timestamps.now());
    return result;
  }

  private FinalDecision decision(String analysisId, String consensusId, Double threshold) {
    FinalDecision decision = new FinalDecision();
    decision.setDecisionId(store.newId("dec"));
    decision.setRequestId("dec-req-1");
    decision.setAnalysisId(analysisId);
    decision.setConsensusResultId(consensusId);
    decision.setFinalDecision("APPROVE");
    decision.setMinimumConfidenceThreshold(threshold);
    decision.setConfidenceScore(0.8);
    decision.setSupportingEvidenceIds(List.of("ev-2", "ev-3"));
    decision.setFinalizedAt(Timestamps.now());
    return decision;
  }
}
