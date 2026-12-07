package com.strata.service;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.dto.ComputeConsensusResponse;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.store.InMemoryStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

class ConsensusServiceTest {

  @Test
  @DisplayName("P3 | Select the weighted winner above the minimum and ignore rejected evidence")
  void groupsClaimsWeightsWinnerAndUpdatesAnalysis() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 2);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", 0.4, AcceptanceStatus.ACCEPTED));
    store.saveEvidence(evidence("ev-2", "ana-1", " approve ", 0.3, AcceptanceStatus.ACCEPTED));
    store.saveEvidence(evidence("ev-3", "ana-1", "Reject", 0.2, AcceptanceStatus.ACCEPTED));
    store.saveEvidence(evidence("ev-4", "ana-1", "Approve", 0.9, AcceptanceStatus.REJECTED));

    ComputeConsensusResponse response = new ConsensusService(store).computeConsensus(
        OWNER, "ana-1");

    assertEquals("Approve", response.getConsensusClaim());
    assertEquals((0.7 / 0.9) * (0.7 / 2), response.getConsensusConfidenceScore(), 0.000001);
    assertEquals(3, response.getEvidenceCount());
    assertEquals(AnalysisStatus.READY, analysis.getStatus());
    assertEquals(response.getConsensusResultId(),
        store.findConsensusByAnalysis("ana-1").orElseThrow().getConsensusResultId());
  }

  // AI-assisted regression coverage for L9.
  @Test
  @DisplayName("P2 | consensus preserves the claim from the lowest numeric evidence ID")
  void preservesClaimSpellingFromLowestNumericEvidenceId() {
    InMemoryStore store = new InMemoryStore();
    store.saveAnalysis(analysis("ana-1", 2));
    store.saveEvidence(evidence("ev-10", "ana-1", "approve", 0.4, AcceptanceStatus.ACCEPTED));
    store.saveEvidence(evidence("ev-2", "ana-1", "APPROVE", 0.7, AcceptanceStatus.ACCEPTED));

    ComputeConsensusResponse response = new ConsensusService(store).computeConsensus(
        OWNER, "ana-1");

    assertEquals("APPROVE", response.getConsensusClaim());
  }

  @Test
  @DisplayName("P1 | Reject accepted evidence below the minimum without changing state")
  void rejectsWhenMinimumEvidenceCountIsNotMet() {
    InMemoryStore store = new InMemoryStore();
    store.saveAnalysis(analysis("ana-1", 2));
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", 1.0, AcceptanceStatus.ACCEPTED));

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(store).computeConsensus(OWNER, "ana-1"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(AnalysisStatus.OPEN, store.findAnalysis("ana-1").orElseThrow().getStatus());
    assertTrue(store.findConsensusByAnalysis("ana-1").isEmpty());
  }

  @Test
  @DisplayName("P9 | Reject non-finite accepted confidence without changing state")
  void rejectsInvalidAcceptedEvidenceWithoutChangingAnalysis() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 1);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", Double.NaN, AcceptanceStatus.ACCEPTED));

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(store).computeConsensus(OWNER, "ana-1"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(AnalysisStatus.OPEN, analysis.getStatus());
    assertEquals(0, store.findConsensusByAnalysis("ana-1").stream().count());
  }

  @Test
  @DisplayName("P5 | Return not found for an unknown analysis")
  void rejectsUnknownAnalysis() {
    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(new InMemoryStore()).computeConsensus(OWNER, "missing"));

    assertEquals(404, exception.getStatusCode().value());
  }

  @Test
  @DisplayName("P7 | Return the stored result for a repeated request")
  void returnsExistingConsensusForRepeatedRequest() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 1);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", 1.0, AcceptanceStatus.ACCEPTED));

    ConsensusService service = new ConsensusService(store);
    ComputeConsensusResponse first = service.computeConsensus(OWNER, "ana-1");
    ComputeConsensusResponse second = service.computeConsensus(OWNER, "ana-1");

    assertEquals(first.getConsensusResultId(), second.getConsensusResultId());
    assertEquals(1, store.findConsensusByAnalysis("ana-1").stream().count());
  }

  @Test
  @DisplayName("P6 | Reject finalized analysis even when consensus exists")
  void rejectsFinalizedAnalysisWithExistingConsensus() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 1);
    analysis.setStatus(AnalysisStatus.FINALIZED);
    store.saveAnalysis(analysis);
    store.saveConsensus(consensus("ana-1", "con-1", "Approve", 0.8));

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(store).computeConsensus(OWNER, "ana-1"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(
        "con-1", store.findConsensusByAnalysis("ana-1").orElseThrow().getConsensusResultId());
    assertEquals(AnalysisStatus.FINALIZED, analysis.getStatus());
  }

  @Test
  @DisplayName("P8 | Keep unanimous low-confidence evidence below full confidence")
  void unanimousLowConfidenceEvidenceDoesNotProduceFullConfidence() {
    InMemoryStore store = new InMemoryStore();
    store.saveAnalysis(analysis("ana-1", 2));
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", 0.1, AcceptanceStatus.ACCEPTED));
    store.saveEvidence(evidence("ev-2", "ana-1", "APPROVE", 0.2, AcceptanceStatus.ACCEPTED));

    ComputeConsensusResponse response = new ConsensusService(store).computeConsensus(
        OWNER, "ana-1");

    assertEquals(0.15, response.getConsensusConfidenceScore(), 0.000001);
  }

  @Test
  @DisplayName("P2 | Compute consensus at the minimum evidence count")
  void unanimousEvidenceConfidenceMatchesAverageSourceConfidence() {
    InMemoryStore store = new InMemoryStore();
    store.saveAnalysis(analysis("ana-1", 2));
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", 0.9, AcceptanceStatus.ACCEPTED));
    store.saveEvidence(evidence("ev-2", "ana-1", "APPROVE", 0.7, AcceptanceStatus.ACCEPTED));

    ComputeConsensusResponse response = new ConsensusService(store).computeConsensus(
        OWNER, "ana-1");

    assertEquals(0.8, response.getConsensusConfidenceScore(), 0.000001);
  }

  @Test
  @DisplayName("P11 | Reject a blank claim with otherwise valid evidence")
  void rejectsBlankClaimWithoutChangingAnalysis() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 1);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence("ev-1", "ana-1", " ", 1.0, AcceptanceStatus.ACCEPTED));

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(store).computeConsensus(OWNER, "ana-1"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(AnalysisStatus.OPEN, analysis.getStatus());
    assertTrue(store.findConsensusByAnalysis("ana-1").isEmpty());
  }

  @ParameterizedTest(name = "{displayName} [{arguments}]")
  @ValueSource(doubles = {-0.01, 1.01})
  @DisplayName("P10 | Reject accepted confidence immediately outside [0, 1]")
  void rejectsOutOfRangeConfidenceWithoutChangingAnalysis(double confidence) {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 1);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", confidence, AcceptanceStatus.ACCEPTED));

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(store).computeConsensus(OWNER, "ana-1"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(AnalysisStatus.OPEN, analysis.getStatus());
    assertTrue(store.findConsensusByAnalysis("ana-1").isEmpty());
  }

  @Test
  @DisplayName("P12 | Reject accepted evidence without an ID")
  void rejectsMissingEvidenceId() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 1);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence("", "ana-1", "Approve", 1.0, AcceptanceStatus.ACCEPTED));

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(store).computeConsensus(OWNER, "ana-1"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(AnalysisStatus.OPEN, analysis.getStatus());
    assertTrue(store.findConsensusByAnalysis("ana-1").isEmpty());
  }

  @ParameterizedTest(name = "{displayName} [{arguments}]")
  @NullAndEmptySource
  @ValueSource(strings = {" ", "\t"})
  @DisplayName("P4 | Reject missing or blank analysis IDs")
  void rejectsBlankAnalysisId(String analysisId) {
    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(new InMemoryStore()).computeConsensus(OWNER, analysisId));

    assertEquals(400, exception.getStatusCode().value());
  }

  @Test
  @DisplayName("P13 | Reject consensus when all accepted confidence scores are zero")
  void rejectsEvidenceWithZeroTotalConfidenceWithoutChangingState() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = analysis("ana-1", 2);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence("ev-1", "ana-1", "Approve", 0.0, AcceptanceStatus.ACCEPTED));
    store.saveEvidence(evidence("ev-2", "ana-1", "Reject", 0.0, AcceptanceStatus.ACCEPTED));

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> new ConsensusService(store).computeConsensus(OWNER, "ana-1"));

    assertEquals(409, exception.getStatusCode().value());
    assertEquals(AnalysisStatus.OPEN, analysis.getStatus());
    assertTrue(store.findConsensusByAnalysis("ana-1").isEmpty());
  }

  private static Analysis analysis(String id, int minimumEvidenceCount) {
    Analysis analysis = new Analysis();
    analysis.setAnalysisId(id);
    analysis.setOwnerClientId(OWNER);
    analysis.setMinimumEvidenceCount(minimumEvidenceCount);
    analysis.setStatus(AnalysisStatus.OPEN);
    return analysis;
  }

  private static ConsensusResult consensus(
      String analysisId, String id, String claim, double confidence) {
    ConsensusResult result = new ConsensusResult();
    result.setAnalysisId(analysisId);
    result.setConsensusResultId(id);
    result.setConsensusClaim(claim);
    result.setConsensusConfidenceScore(confidence);
    return result;
  }

  private static Evidence evidence(
      String id, String analysisId, String claim, double confidence, AcceptanceStatus status) {
    Evidence evidence = new Evidence();
    evidence.setEvidenceId(id);
    evidence.setAnalysisId(analysisId);
    evidence.setClaim(claim);
    evidence.setNormalizedConfidenceScore(confidence);
    evidence.setAcceptanceStatus(status);
    return evidence;
  }
}
