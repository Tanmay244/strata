package com.strata.service;

import static com.strata.TestClients.OTHER;
import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.strata.common.ConflictException;
import com.strata.common.ResourceNotFoundException;
import com.strata.dto.CreateAnalysisRequest;
import com.strata.dto.CreateAnalysisResponse;
import com.strata.dto.FinalizeDecisionRequest;
import com.strata.dto.SubmitEvidenceRequest;
import com.strata.model.AnalysisStatus;
import com.strata.store.InMemoryStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Two clients on one real store: each client's request ids are its own, and an analysis belongs to
 * the client that created it (issue #35). Partition ids O1 to O5 and S1 to S6 are described in
 * docs/design/0002-per-client-scoping.md. AI-generated (Claude Code).
 */
class ClientScopingServiceTest {

  private InMemoryStore store;
  private AnalysisService analyses;
  private EvidenceService evidence;
  private ConflictService conflicts;
  private ConsensusService consensus;
  private DecisionService decisions;

  @BeforeEach
  void setUp() {
    store = new InMemoryStore();
    analyses = new AnalysisService(store);
    evidence = new EvidenceService(store, new ObjectMapper());
    conflicts = new ConflictService(store);
    consensus = new ConsensusService(store);
    decisions = new DecisionService(store);
  }

  @Test
  @DisplayName("O1 | The owner can use all four operations on the analysis")
  void ownerCanUseEveryOperation() {
    String analysisId = readyAnalysis(OWNER, "o1");
    String consensusId = consensus.computeConsensus(OWNER, analysisId).getConsensusResultId();

    assertEquals(1, conflicts.detectConflicts(OWNER, analysisId, null).conflictSeverityScores()
        .size());
    decisions.finalizeDecision(OWNER, analysisId, finalizeRequest("o1-final", consensusId));

    assertEquals(
        AnalysisStatus.FINALIZED, store.findAnalysis(analysisId).orElseThrow().getStatus());
  }

  @Test
  @DisplayName("O2 | Another client gets 404 on all four operations, like an unknown id")
  void otherClientIsTreatedLikeAnUnknownId() {
    String analysisId = readyAnalysis(OWNER, "o2");

    ResponseStatusException unknownEvidence = assertThrows(ResponseStatusException.class,
        () -> evidence.submitEvidence(OTHER, "ana-unknown", evidenceRequest("x", "s", "Approve")));
    ResponseStatusException strangerEvidence = assertThrows(ResponseStatusException.class,
        () -> evidence.submitEvidence(OTHER, analysisId, evidenceRequest("x", "s", "Approve")));
    assertEquals(HttpStatus.NOT_FOUND, strangerEvidence.getStatusCode());
    assertEquals(unknownEvidence.getReason(), strangerEvidence.getReason());

    ResponseStatusException strangerConflicts = assertThrows(ResponseStatusException.class,
        () -> conflicts.detectConflicts(OTHER, analysisId, null));
    assertEquals(HttpStatus.NOT_FOUND, strangerConflicts.getStatusCode());

    ResponseStatusException strangerConsensus = assertThrows(ResponseStatusException.class,
        () -> consensus.computeConsensus(OTHER, analysisId));
    assertEquals(HttpStatus.NOT_FOUND, strangerConsensus.getStatusCode());

    String consensusId = consensus.computeConsensus(OWNER, analysisId).getConsensusResultId();
    ResourceNotFoundException strangerDecision = assertThrows(ResourceNotFoundException.class,
        () -> decisions.finalizeDecision(OTHER, analysisId, finalizeRequest("o2", consensusId)));
    ResourceNotFoundException unknownDecision = assertThrows(ResourceNotFoundException.class,
        () -> decisions.finalizeDecision(OTHER, "ana-unknown", finalizeRequest("o2", consensusId)));
    assertEquals(
        unknownDecision.getMessage().replace("ana-unknown", analysisId),
        strangerDecision.getMessage());
  }

  @Test
  @DisplayName("O3 | An unknown analysis id is still 404 for its would-be owner")
  void unknownAnalysisIsNotFound() {
    assertThrows(ResourceNotFoundException.class,
        () -> decisions.finalizeDecision(OWNER, "ana-unknown", finalizeRequest("o3", "con-1")));
  }

  @Test
  @DisplayName("O4 | A rejected call from another client changes nothing")
  void rejectedStrangerCallLeavesTheAnalysisUntouched() {
    String analysisId = readyAnalysis(OWNER, "o4");
    int evidenceBefore = store.findEvidenceByAnalysis(analysisId).size();

    assertThrows(ResponseStatusException.class,
        () -> evidence.submitEvidence(OTHER, analysisId, evidenceRequest("o4-x", "s9", "Reject")));
    assertThrows(
        ResponseStatusException.class, () -> consensus.computeConsensus(OTHER, analysisId));

    assertEquals(evidenceBefore, store.findEvidenceByAnalysis(analysisId).size());
    assertEquals(AnalysisStatus.OPEN, store.findAnalysis(analysisId).orElseThrow().getStatus());
    assertTrue(store.findConsensusByAnalysis(analysisId).isEmpty());
    assertTrue(store.findDecisionByAnalysis(analysisId).isEmpty());
  }

  @Test
  @DisplayName("O5 | An analysis with no owner is not reachable by any client")
  void analysisWithoutOwnerIsNotReachable() {
    var orphan = new com.strata.model.Analysis();
    orphan.setAnalysisId("ana-orphan");
    orphan.setStatus(AnalysisStatus.OPEN);
    store.saveAnalysis(orphan);

    assertThrows(ResponseStatusException.class,
        () -> evidence.submitEvidence(OWNER, "ana-orphan", evidenceRequest("o5", "s", "Approve")));
    assertThrows(ResponseStatusException.class,
        () -> conflicts.detectConflicts(OWNER, "ana-orphan", null));
  }

  @Test
  @DisplayName("S1 | Two clients create with the same requestId and get separate analyses")
  void sameRequestIdFromTwoClientsCreatesTwoAnalyses() {
    CreateAnalysisResponse first = analyses.createAnalysis(OWNER, createRequest("r1", "Deploy?"));
    CreateAnalysisResponse second = analyses.createAnalysis(OTHER, createRequest("r1", "Deploy?"));

    assertNotEquals(first.getAnalysisId(), second.getAnalysisId());
    assertFalse(first.isReplayed());
    assertFalse(second.isReplayed());
    assertEquals(OWNER, store.findAnalysis(first.getAnalysisId()).orElseThrow().getOwnerClientId());
    assertEquals(
        OTHER, store.findAnalysis(second.getAnalysisId()).orElseThrow().getOwnerClientId());
  }

  @Test
  @DisplayName("S2 | The same client repeating the same body gets the original back")
  void sameClientReplayReturnsTheOriginal() {
    CreateAnalysisResponse first = analyses.createAnalysis(OWNER, createRequest("r2", "Deploy?"));
    CreateAnalysisResponse again = analyses.createAnalysis(OWNER, createRequest("r2", "Deploy?"));

    assertEquals(first.getAnalysisId(), again.getAnalysisId());
    assertTrue(again.isReplayed());
  }

  @Test
  @DisplayName("S3 | The same client reusing a requestId with a different body gets 409")
  void sameClientDifferentBodyIsRejected() {
    analyses.createAnalysis(OWNER, createRequest("r3", "Deploy?"));

    assertThrows(ConflictException.class,
        () -> analyses.createAnalysis(OWNER, createRequest("r3", "Another topic")));
  }

  @Test
  @DisplayName("S4 | Two clients submit evidence with the same requestId to their own analyses")
  void sameEvidenceRequestIdFromTwoClients() {
    String mine = analyses.createAnalysis(OWNER, createRequest("s4-a", "Deploy?")).getAnalysisId();
    String theirs =
        analyses.createAnalysis(OTHER, createRequest("s4-b", "Deploy?")).getAnalysisId();

    var first = evidence.submitEvidence(OWNER, mine, evidenceRequest("e1", "s1", "Approve"));
    var second = evidence.submitEvidence(OTHER, theirs, evidenceRequest("e1", "s1", "Approve"));

    assertNotEquals(first.evidenceId(), second.evidenceId());
    assertEquals(1, store.findEvidenceByAnalysis(mine).size());
    assertEquals(1, store.findEvidenceByAnalysis(theirs).size());
  }

  @Test
  @DisplayName("S5 | Two clients finalize their own analyses with the same requestId")
  void sameDecisionRequestIdFromTwoClients() {
    String mine = readyAnalysis(OWNER, "s5-a");
    String theirs = readyAnalysis(OTHER, "s5-b");
    String mineConsensus = consensus.computeConsensus(OWNER, mine).getConsensusResultId();
    String theirConsensus = consensus.computeConsensus(OTHER, theirs).getConsensusResultId();

    var first = decisions.finalizeDecision(OWNER, mine, finalizeRequest("d1", mineConsensus));
    var second = decisions.finalizeDecision(OTHER, theirs, finalizeRequest("d1", theirConsensus));

    assertNotEquals(first.getDecisionId(), second.getDecisionId());
    assertEquals(AnalysisStatus.FINALIZED, store.findAnalysis(mine).orElseThrow().getStatus());
    assertEquals(AnalysisStatus.FINALIZED, store.findAnalysis(theirs).orElseThrow().getStatus());
  }

  @Test
  @DisplayName("S6 | Another client sending the owner's requestId never gets the owner's record")
  void strangerReusingAnOwnersRequestIdGetsNotFound() {
    String analysisId = analyses.createAnalysis(OWNER, createRequest("s6", "Deploy?"))
        .getAnalysisId();
    evidence.submitEvidence(OWNER, analysisId, evidenceRequest("e6", "s1", "Approve"));

    ResponseStatusException stranger = assertThrows(ResponseStatusException.class,
        () -> evidence.submitEvidence(OTHER, analysisId, evidenceRequest("e6", "s1", "Approve")));

    assertEquals(HttpStatus.NOT_FOUND, stranger.getStatusCode());
    assertEquals(1, store.findEvidenceByAnalysis(analysisId).size());
  }

  // AI-generated (Claude Code): K5 from docs/partitions/api/finalize-decision.md.
  @Test
  @DisplayName("K5 | After the owner has finalized, another client reusing the requestId gets 404")
  void strangerReusingFinalizedRequestIdGetsNotFound() {
    String analysisId = readyAnalysis(OWNER, "k5");
    String consensusId = consensus.computeConsensus(OWNER, analysisId).getConsensusResultId();
    var finalized =
        decisions.finalizeDecision(OWNER, analysisId, finalizeRequest("d-k5", consensusId));

    assertThrows(ResourceNotFoundException.class,
        () -> decisions.finalizeDecision(OTHER, analysisId, finalizeRequest("d-k5", consensusId)));

    assertEquals(
        finalized.getDecisionId(),
        store.findDecisionByAnalysis(analysisId).orElseThrow().getDecisionId());
    assertEquals(
        finalized.getDecisionId(),
        decisions.finalizeDecision(OWNER, analysisId, finalizeRequest("d-k5", consensusId))
            .getDecisionId());
  }

  /** Creates an analysis for the client with two accepted, disagreeing pieces of evidence. */
  private String readyAnalysis(String clientId, String prefix) {
    String analysisId =
        analyses.createAnalysis(clientId, createRequest(prefix + "-create", "Deploy?"))
            .getAnalysisId();
    evidence.submitEvidence(
        clientId, analysisId, evidenceRequest(prefix + "-e1", "source-a", "Approve"));
    evidence.submitEvidence(
        clientId, analysisId, evidenceRequest(prefix + "-e2", "source-b", "Reject"));
    return analysisId;
  }

  private static CreateAnalysisRequest createRequest(String requestId, String topic) {
    CreateAnalysisRequest request = new CreateAnalysisRequest();
    request.setRequestId(requestId);
    request.setTopic(topic);
    return request;
  }

  private static SubmitEvidenceRequest evidenceRequest(
      String requestId, String sourceId, String claim) {
    SubmitEvidenceRequest request = new SubmitEvidenceRequest();
    request.setRequestId(requestId);
    request.setSourceId(sourceId);
    request.setClaim(claim);
    request.setConfidenceScore(0.8);
    request.setEvidenceType("review");
    return request;
  }

  private static FinalizeDecisionRequest finalizeRequest(
      String requestId, String consensusResultId) {
    FinalizeDecisionRequest request = new FinalizeDecisionRequest();
    request.setRequestId(requestId);
    request.setConsensusResultId(consensusResultId);
    return request;
  }
}
