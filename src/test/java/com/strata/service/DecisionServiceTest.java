package com.strata.service;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.strata.common.ConflictException;
import com.strata.common.InvalidRequestException;
import com.strata.common.ResourceNotFoundException;
import com.strata.common.UnprocessableException;
import com.strata.dto.FinalizeDecisionRequest;
import com.strata.dto.FinalizeDecisionResponse;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import com.strata.store.InMemoryStore;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DecisionServiceTest {

  private static final String ANALYSIS_ID = "ana-1";
  private static final String CONSENSUS_ID = "con-1";

  // A spy on a real store: the service needs real receipts and transactions, and the tests can
  // still stub reads and verify saves. Changed from a mock for W2 (#31), AI-assisted (Claude Code).
  @Spy private InMemoryStore store = new InMemoryStore();

  private DecisionService service;
  private Analysis analysis;

  @BeforeEach
  void setUp() {
    service = new DecisionService(store);
    analysis = new Analysis();
    analysis.setAnalysisId(ANALYSIS_ID);
    analysis.setOwnerClientId(OWNER);
    analysis.setStatus(AnalysisStatus.READY);

    ConsensusResult consensus = new ConsensusResult();
    consensus.setConsensusResultId(CONSENSUS_ID);
    consensus.setAnalysisId(ANALYSIS_ID);
    consensus.setConsensusClaim("adopt option A");
    consensus.setConsensusConfidenceScore(0.8);

    when(store.findAnalysis(ANALYSIS_ID)).thenReturn(Optional.of(analysis));
    when(store.findConsensusByAnalysis(ANALYSIS_ID)).thenReturn(Optional.of(consensus));
    when(store.findEvidenceByAnalysis(ANALYSIS_ID))
        .thenReturn(
            List.of(
                evidence("ev-1", AcceptanceStatus.ACCEPTED),
                evidence("ev-2", AcceptanceStatus.REJECTED),
                evidence("ev-3", AcceptanceStatus.ACCEPTED)));
    when(store.newId("dec")).thenReturn("dec-1", "dec-2");
  }

  private static Evidence evidence(String id, AcceptanceStatus status) {
    Evidence item = new Evidence();
    item.setEvidenceId(id);
    item.setAnalysisId(ANALYSIS_ID);
    item.setAcceptanceStatus(status);
    return item;
  }

  private static FinalizeDecisionRequest request(
      String requestId, String consensusId, Double threshold) {
    FinalizeDecisionRequest request = new FinalizeDecisionRequest();
    request.setRequestId(requestId);
    request.setConsensusResultId(consensusId);
    request.setMinimumConfidenceThreshold(threshold);
    return request;
  }

  @Test
  void finalizesDecisionFromConsensus() {
    FinalizeDecisionResponse response =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.5));

    assertEquals("dec-1", response.getDecisionId());
    assertEquals("adopt option A", response.getFinalDecision());
    assertEquals(0.8, response.getConfidenceScore());
    assertEquals(AnalysisStatus.FINALIZED, response.getAnalysisStatus());
    assertEquals(List.of("ev-1", "ev-3"), response.getSupportingEvidenceIds());

    ArgumentCaptor<FinalDecision> saved = ArgumentCaptor.forClass(FinalDecision.class);
    verify(store).saveDecision(saved.capture());
    assertEquals(ANALYSIS_ID, saved.getValue().getAnalysisId());
    assertEquals(CONSENSUS_ID, saved.getValue().getConsensusResultId());
    assertEquals(AnalysisStatus.FINALIZED, analysis.getStatus());
    verify(store).saveAnalysis(analysis);
  }

  @Test
  void skipsThresholdCheckWhenNotSupplied() {
    FinalizeDecisionResponse response =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, null));

    assertEquals(AnalysisStatus.FINALIZED, response.getAnalysisStatus());
  }

  @Test
  void acceptsScoreExactlyAtThreshold() {
    FinalizeDecisionResponse response =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.8));

    assertEquals("dec-1", response.getDecisionId());
  }

  @Test
  void repeatedRequestIdReturnsOriginalDecision() {
    FinalizeDecisionResponse first =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, null));
    FinalizeDecisionResponse second =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, null));

    assertEquals(first.getDecisionId(), second.getDecisionId());
    assertEquals(AnalysisStatus.FINALIZED, second.getAnalysisStatus());
    verify(store, times(1)).saveDecision(any(FinalDecision.class));
  }

  // AI-generated (Claude Code): tests for finding L3, requestId replay across analyses.
  // Partitions for a repeated requestId: D1 identical request (replay, 200), D2 different
  // analysis (409), D3 different consensusResultId (409), D4 different threshold (409),
  // D5 same non-null threshold (replay), D6 threshold added or removed (409).
  @Test
  void repeatedRequestIdWithSameThresholdReturnsOriginalDecision() {
    FinalizeDecisionResponse first =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.5));
    FinalizeDecisionResponse second =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.5));

    assertEquals(first.getDecisionId(), second.getDecisionId());
    verify(store, times(1)).saveDecision(any(FinalDecision.class));
  }

  @Test
  void repeatedRequestIdForDifferentAnalysisIsRejected() {
    service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, null));

    assertThrows(
        ConflictException.class,
        () -> service.finalizeDecision(OWNER, "ana-2", request("req-1", CONSENSUS_ID, null)));
    verify(store, times(1)).saveDecision(any(FinalDecision.class));
  }

  @Test
  void repeatedRequestIdWithDifferentConsensusResultIdIsRejected() {
    service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, null));

    assertThrows(
        ConflictException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", "con-other", null)));
    verify(store, times(1)).saveDecision(any(FinalDecision.class));
  }

  @Test
  void repeatedRequestIdWithDifferentThresholdIsRejected() {
    service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.5));

    assertThrows(
        ConflictException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.9)));
    verify(store, times(1)).saveDecision(any(FinalDecision.class));
  }

  @Test
  void repeatedRequestIdThatAddsThresholdIsRejected() {
    service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, null));

    assertThrows(
        ConflictException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.5)));
  }

  @Test
  void rejectsNullBody() {
    assertThrows(InvalidRequestException.class, () -> service.finalizeDecision(
        OWNER, ANALYSIS_ID, null));
  }

  @Test
  void rejectsMissingRequestId() {
    assertThrows(
        InvalidRequestException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request(null, CONSENSUS_ID, null)));
  }

  @Test
  void rejectsMissingConsensusResultId() {
    assertThrows(
        InvalidRequestException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", " ", null)));
  }

  // AI-generated (Claude Code): T4 and T9 from docs/partitions/api/finalize-decision.md.
  @Test
  @DisplayName("T4 | A threshold of 1.0 succeeds when the consensus score is also 1.0")
  void acceptsThresholdOfOneWhenTheScoreIsOne() {
    ConsensusResult perfect = new ConsensusResult();
    perfect.setConsensusResultId(CONSENSUS_ID);
    perfect.setAnalysisId(ANALYSIS_ID);
    perfect.setConsensusClaim("adopt option A");
    perfect.setConsensusConfidenceScore(1.0);
    when(store.findConsensusByAnalysis(ANALYSIS_ID)).thenReturn(Optional.of(perfect));

    FinalizeDecisionResponse response =
        service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 1.0));

    assertEquals(AnalysisStatus.FINALIZED, response.getAnalysisStatus());
    assertEquals(1.0, response.getConfidenceScore());
  }

  @Test
  @DisplayName("T9 | A NaN threshold is rejected with 400 and nothing is saved")
  void rejectsNanThreshold() {
    assertThrows(
        InvalidRequestException.class,
        () -> service.finalizeDecision(
            OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, Double.NaN)));
    verify(store, never()).saveDecision(any(FinalDecision.class));
  }

  @Test
  void rejectsThresholdOutOfRange() {
    assertThrows(
        InvalidRequestException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 1.5)));
    assertThrows(
        InvalidRequestException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, -0.1)));
  }

  @Test
  void rejectsUnknownAnalysis() {
    when(store.findAnalysis("missing")).thenReturn(Optional.empty());

    assertThrows(
        ResourceNotFoundException.class,
        () -> service.finalizeDecision(OWNER, "missing", request("req-1", CONSENSUS_ID, null)));
  }

  @Test
  void rejectsAlreadyFinalizedAnalysis() {
    analysis.setStatus(AnalysisStatus.FINALIZED);

    assertThrows(
        ConflictException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-2", CONSENSUS_ID, null)));
    verify(store, never()).saveDecision(any(FinalDecision.class));
  }

  @Test
  void rejectsWhenNoConsensusExists() {
    when(store.findConsensusByAnalysis(ANALYSIS_ID)).thenReturn(Optional.empty());

    assertThrows(
        UnprocessableException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, null)));
    verify(store, never()).saveDecision(any(FinalDecision.class));
  }

  @Test
  void rejectsMismatchedConsensusResultId() {
    UnprocessableException ex =
        assertThrows(
            UnprocessableException.class,
            () -> service.finalizeDecision(
                OWNER, ANALYSIS_ID, request("req-1", "con-other", null)));

    assertTrue(ex.getMessage().contains("does not match"));
    verify(store, never()).saveDecision(any(FinalDecision.class));
  }

  @Test
  void rejectsConfidenceBelowThreshold() {
    assertThrows(
        UnprocessableException.class,
        () -> service.finalizeDecision(OWNER, ANALYSIS_ID, request("req-1", CONSENSUS_ID, 0.9)));
    assertEquals(AnalysisStatus.READY, analysis.getStatus());
    verify(store, never()).saveDecision(any(FinalDecision.class));
  }
}
