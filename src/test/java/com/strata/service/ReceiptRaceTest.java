package com.strata.service;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.strata.common.ConflictException;
import com.strata.dto.CreateAnalysisRequest;
import com.strata.dto.CreateAnalysisResponse;
import com.strata.dto.FinalizeDecisionRequest;
import com.strata.dto.SubmitEvidenceRequest;
import com.strata.store.InMemoryStore;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * The lost-race path of each idempotent operation: the first receipt lookup sees nothing, then
 * claiming the receipt fails because a concurrent request with the same requestId committed in
 * between. The service must answer from the winner's record (or 409 if the bodies differ) and
 * must not leave a second record behind.
 *
 * <p>For evidence and decisions the race can only cross analyses: two requests on the same
 * analysis are ordered by its lock, so the second already sees the first one's receipt.
 *
 * <p>Partitions: docs/partitions/units/IdempotencyReceipts.md.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class ReceiptRaceTest {

  private InMemoryStore store;
  private AnalysisService analyses;
  private EvidenceService evidence;
  private ConsensusService consensus;
  private DecisionService decisions;

  @BeforeEach
  void setUp() {
    store = spy(new InMemoryStore());
    analyses = new AnalysisService(store);
    evidence = new EvidenceService(store, new ObjectMapper());
    consensus = new ConsensusService(store);
    decisions = new DecisionService(store);
  }

  @Test
  @DisplayName("IR12 | Create that loses the receipt race replays the winner")
  void createAnalysisThatLosesTheRaceReplaysTheWinner() {
    CreateAnalysisResponse winner = analyses.createAnalysis(
        OWNER, createRequest("req-1", "Deploy?"));
    hideReceiptOnce(AnalysisService.OPERATION, "req-1");

    CreateAnalysisResponse loser = analyses.createAnalysis(
        OWNER, createRequest("req-1", "Deploy?"));

    assertTrue(loser.isReplayed());
    assertEquals(winner.getAnalysisId(), loser.getAnalysisId());
  }

  @Test
  @DisplayName("IR13 | Create that loses the race with another body gets 409")
  void createAnalysisThatLosesTheRaceWithOtherBodyIsRejected() {
    analyses.createAnalysis(OWNER, createRequest("req-1", "Deploy?"));
    hideReceiptOnce(AnalysisService.OPERATION, "req-1");

    assertThrows(ConflictException.class,
        () -> analyses.createAnalysis(OWNER, createRequest("req-1", "Something else")));
  }

  @Test
  @DisplayName("IR13 | Evidence that loses the race for another analysis gets 409")
  void submitEvidenceThatLosesTheRaceForAnotherAnalysisIsRejected() {
    String first = openAnalysis("ana-1");
    String second = openAnalysis("ana-2");
    evidence.submitEvidence(OWNER, first, evidenceRequest("ev-req", "agent-a"));
    hideReceiptOnce(EvidenceService.OPERATION, "ev-req");

    ResponseStatusException conflict = assertThrows(ResponseStatusException.class,
        () -> evidence.submitEvidence(OWNER, second, evidenceRequest("ev-req", "agent-a")));

    assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
  }

  @Test
  @DisplayName("IR13 | Finalize that loses the race for another analysis gets 409")
  void finalizeThatLosesTheRaceForAnotherAnalysisIsRejected() {
    String first = openAnalysis("ana-1");
    evidence.submitEvidence(OWNER, first, evidenceRequest("ev-1", "agent-a"));
    String firstConsensus = consensus.computeConsensus(OWNER, first).getConsensusResultId();
    decisions.finalizeDecision(OWNER, first, finalizeRequest("dec-req", firstConsensus));
    String second = openAnalysis("ana-2");
    evidence.submitEvidence(OWNER, second, evidenceRequest("ev-2", "agent-a"));
    String secondConsensus = consensus.computeConsensus(OWNER, second).getConsensusResultId();
    hideReceiptOnce(DecisionService.OPERATION, "dec-req");

    assertThrows(ConflictException.class,
        () -> decisions.finalizeDecision(
            OWNER, second, finalizeRequest("dec-req", secondConsensus)));
    assertTrue(store.findDecisionByAnalysis(second).isEmpty());
  }

  /** Makes the next lookup of this receipt miss, as if the winner had not committed yet. */
  private void hideReceiptOnce(String operation, String requestId) {
    doReturn(Optional.empty())
        .doCallRealMethod()
        .when(store)
        .findReceipt(OWNER, operation, requestId);
  }

  private String openAnalysis(String requestId) {
    return analyses.createAnalysis(OWNER, createRequest(requestId, "Deploy?")).getAnalysisId();
  }

  private static CreateAnalysisRequest createRequest(String requestId, String topic) {
    CreateAnalysisRequest request = new CreateAnalysisRequest();
    request.setRequestId(requestId);
    request.setTopic(topic);
    return request;
  }

  private static SubmitEvidenceRequest evidenceRequest(String requestId, String sourceId) {
    SubmitEvidenceRequest request = new SubmitEvidenceRequest();
    request.setRequestId(requestId);
    request.setSourceId(sourceId);
    request.setClaim("APPROVE");
    request.setConfidenceScore(0.8);
    request.setEvidenceType("review");
    return request;
  }

  private static FinalizeDecisionRequest finalizeRequest(String requestId, String consensusId) {
    FinalizeDecisionRequest request = new FinalizeDecisionRequest();
    request.setRequestId(requestId);
    request.setConsensusResultId(consensusId);
    return request;
  }
}
