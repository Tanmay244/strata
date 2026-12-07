package com.strata.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.model.Analysis;
import com.strata.model.ConsensusResult;
import com.strata.model.Evidence;
import com.strata.model.FinalDecision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InMemoryStoreTest {

  @Test
  void newIdIsUniqueAndPrefixed() {
    InMemoryStore store = new InMemoryStore();

    assertEquals("ana-1", store.newId("ana"));
    assertEquals("ana-2", store.newId("ana"));
  }

  @Test
  void savedAnalysisCanBeFound() {
    InMemoryStore store = new InMemoryStore();
    Analysis analysis = new Analysis();
    analysis.setAnalysisId("ana-1");

    store.saveAnalysis(analysis);

    assertEquals(analysis, store.findAnalysis("ana-1").orElseThrow());
    assertTrue(store.findAnalysis("nope").isEmpty());
  }

  @Test
  void evidenceIsGroupedByAnalysis() {
    InMemoryStore store = new InMemoryStore();
    store.saveEvidence(evidence("ev-1", "ana-1"));
    store.saveEvidence(evidence("ev-2", "ana-1"));
    store.saveEvidence(evidence("ev-3", "ana-2"));

    assertEquals(2, store.findEvidenceByAnalysis("ana-1").size());
    assertEquals(1, store.findEvidenceByAnalysis("ana-2").size());
  }

  // AI-generated (Codex)
  @Test
  @DisplayName("S1 | Reset clears every record type and restarts ID allocation")
  void resetClearsEverything() {
    InMemoryStore store = new InMemoryStore();
    String analysisId = store.newId("ana");
    Analysis analysis = new Analysis();
    analysis.setAnalysisId(analysisId);
    store.saveAnalysis(analysis);
    store.saveEvidence(evidence(store.newId("ev"), analysisId));
    ConsensusResult consensus = new ConsensusResult();
    consensus.setAnalysisId(analysisId);
    consensus.setConsensusResultId(store.newId("con"));
    store.saveConsensus(consensus);
    FinalDecision decision = new FinalDecision();
    decision.setAnalysisId(analysisId);
    decision.setDecisionId(store.newId("dec"));
    decision.setConsensusResultId(consensus.getConsensusResultId());
    store.saveDecision(decision);

    assertEquals(analysis, store.findAnalysis(analysisId).orElseThrow());
    assertEquals(1, store.findEvidenceByAnalysis(analysisId).size());
    assertEquals(consensus, store.findConsensusByAnalysis(analysisId).orElseThrow());
    assertEquals(decision, store.findDecisionByAnalysis(analysisId).orElseThrow());

    store.reset();

    assertTrue(store.findAnalysis(analysisId).isEmpty());
    assertTrue(store.findEvidenceByAnalysis(analysisId).isEmpty());
    assertTrue(store.findConsensusByAnalysis(analysisId).isEmpty());
    assertTrue(store.findDecisionByAnalysis(analysisId).isEmpty());
    assertEquals(analysisId, store.newId("ana"));
  }

  private static Evidence evidence(String evidenceId, String analysisId) {
    Evidence item = new Evidence();
    item.setEvidenceId(evidenceId);
    item.setAnalysisId(analysisId);
    return item;
  }
}
