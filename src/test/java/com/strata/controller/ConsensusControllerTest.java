package com.strata.controller;

import static com.strata.TestClients.CLIENT_ATTRIBUTE;
import static com.strata.TestClients.OWNER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.strata.dto.ComputeConsensusResponse;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.ConsensusResult;
import com.strata.service.ConsensusService;
import com.strata.store.InMemoryStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class ConsensusControllerTest {

  @Test
  @DisplayName("C4 | Serialize the computed consensus response")
  void returnsConsensusResponse() throws Exception {
    StubConsensusService service = new StubConsensusService();
    service.response = new ComputeConsensusResponse("con-1", "Approve", 0.75, 2);

    mockMvc(service).perform(post("/analyses/ana-1/consensus").requestAttr(CLIENT_ATTRIBUTE, OWNER))
        .andExpect(status().isOk())
        .andExpect(content().json("""
            {
              "consensusResultId": "con-1",
              "consensusClaim": "Approve",
              "consensusConfidenceScore": 0.75,
              "evidenceCount": 2
            }
            """));
  }

  @Test
  @DisplayName("C6 | Map service errors to the corresponding HTTP status")
  void mapsServiceErrorsToHttpStatus() throws Exception {
    StubConsensusService service = new StubConsensusService();
    service.failure = new ResponseStatusException(
        org.springframework.http.HttpStatus.NOT_FOUND, "Analysis does not exist");

    mockMvc(service).perform(post("/analyses/missing/consensus")
        .requestAttr(CLIENT_ATTRIBUTE, OWNER))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("C5 | Return the JSON response content type")
  void exposesJsonContentType() throws Exception {
    StubConsensusService service = new StubConsensusService();
    service.response = new ComputeConsensusResponse("con-1", "Approve", 1.0, 1);

    mockMvc(service).perform(post("/analyses/ana-1/consensus").requestAttr(CLIENT_ATTRIBUTE, OWNER)
            .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
  }

  @Test
  @DisplayName("C7 | Return conflict for a finalized analysis with stored consensus")
  void finalizedAnalysisWithExistingConsensusReturnsConflict() throws Exception {
    Analysis analysis = new Analysis();
    analysis.setAnalysisId("ana-1");
    analysis.setOwnerClientId(OWNER);
    analysis.setStatus(AnalysisStatus.FINALIZED);
    InMemoryStore store = new InMemoryStore();
    store.saveAnalysis(analysis);

    ConsensusResult result = new ConsensusResult();
    result.setAnalysisId("ana-1");
    result.setConsensusResultId("con-1");
    result.setConsensusClaim("Approve");
    result.setConsensusConfidenceScore(0.8);
    store.saveConsensus(result);

    ConsensusService service = new ConsensusService(store);

    mockMvc(service).perform(post("/analyses/ana-1/consensus").requestAttr(CLIENT_ATTRIBUTE, OWNER))
        .andExpect(status().isConflict());
  }

  private static MockMvc mockMvc(ConsensusService service) {
    return MockMvcBuilders.standaloneSetup(new ConsensusController(service)).build();
  }

  private static final class StubConsensusService extends ConsensusService {

    private ComputeConsensusResponse response;
    private ResponseStatusException failure;

    private StubConsensusService() {
      super(null);
    }

    @Override
    public synchronized ComputeConsensusResponse computeConsensus(
        String clientId, String analysisId) {
      if (failure != null) {
        throw failure;
      }
      return response;
    }
  }
}
