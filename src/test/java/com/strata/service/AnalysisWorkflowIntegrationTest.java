package com.strata.service;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.common.UnprocessableException;
import com.strata.dto.CreateAnalysisRequest;
import com.strata.dto.FinalizeDecisionRequest;
import com.strata.dto.SubmitEvidenceRequest;
import com.strata.model.AnalysisStatus;
import com.strata.store.InMemoryStore;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

// AI-generated (Codex)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AnalysisWorkflowIntegrationTest {

  @Autowired private AnalysisService analyses;
  @Autowired private EvidenceService evidence;
  @Autowired private ConflictService conflicts;
  @Autowired private ConsensusService consensus;
  @Autowired private DecisionService decisions;
  @Autowired private InMemoryStore store;

  @Test
  @DisplayName("W1 | Services share accepted evidence through finalization")
  void finalizesDecisionFromSubmittedEvidence() {
    String analysisId = createAnalysis("workflow-create", 2);
    final var approve = evidence.submitEvidence(OWNER, analysisId,
        submission("workflow-vote-a", "reviewer-a", "Approve", 0.75));
    final var reject = evidence.submitEvidence(OWNER, analysisId,
        submission("workflow-vote-b", "reviewer-b", "Reject", 0.25));

    var report = conflicts.detectConflicts(OWNER, analysisId, 0.5);
    assertEquals(List.of(0.5), report.conflictSeverityScores());
    assertEquals(Set.of("reviewer-a", "reviewer-b"),
        Set.copyOf(report.conflictingSourcePairs().get(0)));
    assertEquals(AnalysisStatus.OPEN, statusOf(analysisId));

    var result = consensus.computeConsensus(OWNER, analysisId);
    assertEquals("Approve", result.getConsensusClaim());
    assertEquals(0.5625, result.getConsensusConfidenceScore(), 1e-9);
    assertEquals(2, result.getEvidenceCount());
    assertEquals(AnalysisStatus.READY, statusOf(analysisId));

    var lateSubmission = submission("workflow-late", "reviewer-c", "Approve", 0.8);
    var closed = assertThrows(ResponseStatusException.class,
        () -> evidence.submitEvidence(OWNER, analysisId, lateSubmission));
    assertEquals(HttpStatus.CONFLICT, closed.getStatusCode());
    assertEquals(2, store.findEvidenceByAnalysis(analysisId).size());

    var request = decision("workflow-finalize", result.getConsensusResultId());
    request.setMinimumConfidenceThreshold(0.5625);
    var finalized = decisions.finalizeDecision(OWNER, analysisId, request);
    assertEquals("Approve", finalized.getFinalDecision());
    assertEquals(0.5625, finalized.getConfidenceScore(), 1e-9);
    assertEquals(Set.of(approve.evidenceId(), reject.evidenceId()),
        Set.copyOf(finalized.getSupportingEvidenceIds()));
    assertEquals(AnalysisStatus.FINALIZED, statusOf(analysisId));
    var saved = store.findDecisionByAnalysis(analysisId).orElseThrow();
    assertEquals(finalized.getDecisionId(), saved.getDecisionId());
    assertEquals(result.getConsensusResultId(), saved.getConsensusResultId());
  }

  @Test
  @DisplayName("W2 | Insufficient evidence and early finalization leave the analysis retryable")
  void retriesSuccessfullyWhenTheTargetAnalysisHasEnoughEvidence() {
    String analysisId = createAnalysis("retry-target", 2);
    String otherId = createAnalysis("retry-other", 1);
    var first = submission("retry-first", "reviewer-a", "Approve", 0.8);
    var receipt = evidence.submitEvidence(OWNER, analysisId, first);
    assertEquals(receipt, evidence.submitEvidence(OWNER, analysisId, first));
    evidence.submitEvidence(
        OWNER, otherId, submission("retry-other-vote", "reviewer-b", "Reject", 1));

    var tooFew = assertThrows(ResponseStatusException.class,
        () -> consensus.computeConsensus(OWNER, analysisId));
    assertEquals(HttpStatus.CONFLICT, tooFew.getStatusCode());
    var request = decision("retry-finalize", "pending-consensus");
    assertThrows(UnprocessableException.class,
        () -> decisions.finalizeDecision(OWNER, analysisId, request));
    assertEquals(AnalysisStatus.OPEN, statusOf(analysisId));
    assertTrue(store.findConsensusByAnalysis(analysisId).isEmpty());
    assertTrue(store.findDecisionByAnalysis(analysisId).isEmpty());

    final var second = evidence.submitEvidence(OWNER, analysisId,
        submission("retry-second", "reviewer-c", "Approve", 0.4));
    var result = consensus.computeConsensus(OWNER, analysisId);
    assertEquals(2, result.getEvidenceCount());
    assertEquals(0.6, result.getConsensusConfidenceScore(), 1e-9);
    request.setConsensusResultId(result.getConsensusResultId());
    var finalized = decisions.finalizeDecision(OWNER, analysisId, request);
    assertEquals(Set.of(receipt.evidenceId(), second.evidenceId()),
        Set.copyOf(finalized.getSupportingEvidenceIds()));
    assertEquals(finalized.getDecisionId(),
        decisions.finalizeDecision(OWNER, analysisId, request).getDecisionId());
    assertEquals(AnalysisStatus.FINALIZED, statusOf(analysisId));
    assertEquals(AnalysisStatus.OPEN, statusOf(otherId));
    assertTrue(store.findDecisionByAnalysis(otherId).isEmpty());
  }

  private String createAnalysis(String requestId, int minimumEvidenceCount) {
    CreateAnalysisRequest request = new CreateAnalysisRequest();
    request.setRequestId(requestId);
    request.setTopic("Should we deploy?");
    request.setMinimumEvidenceCount(minimumEvidenceCount);
    return analyses.createAnalysis(OWNER, request).getAnalysisId();
  }

  private AnalysisStatus statusOf(String analysisId) {
    return store.findAnalysis(analysisId).orElseThrow().getStatus();
  }

  private static SubmitEvidenceRequest submission(
      String requestId, String sourceId, String claim, double confidence) {
    SubmitEvidenceRequest request = new SubmitEvidenceRequest();
    request.setRequestId(requestId);
    request.setSourceId(sourceId);
    request.setClaim(claim);
    request.setConfidenceScore(confidence);
    request.setEvidenceType("review");
    return request;
  }

  private static FinalizeDecisionRequest decision(String requestId, String consensusResultId) {
    FinalizeDecisionRequest request = new FinalizeDecisionRequest();
    request.setRequestId(requestId);
    request.setConsensusResultId(consensusResultId);
    return request;
  }
}
