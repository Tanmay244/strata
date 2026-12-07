package com.strata.controller;

import static com.strata.TestClients.CLIENT_ATTRIBUTE;
import static com.strata.TestClients.OWNER;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.strata.common.GlobalExceptionHandler;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.service.EvidenceService;
import com.strata.store.InMemoryStore;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** HTTP tests using the real M3 service and test analyses. AI-generated (Codex). */
class EvidenceControllerTest {

  private static final String ENDPOINT = "/analyses/ana-test/evidence";
  private final ObjectMapper mapper = new ObjectMapper();
  private InMemoryStore store;
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    store = new InMemoryStore();
    Analysis analysis = new Analysis();
    analysis.setAnalysisId("ana-test");
    analysis.setOwnerClientId(OWNER);
    analysis.setStatus(AnalysisStatus.OPEN);
    store.saveAnalysis(analysis);
    mvc = MockMvcBuilders.standaloneSetup(
        new EvidenceController(new EvidenceService(store, mapper)))
        .setControllerAdvice(new GlobalExceptionHandler()).build();
  }

  @Test
  @DisplayName("B1, S1, R1 | Return a receipt and replay the same JSON")
  void returnsReceiptAndReplaysIdenticalJson() throws Exception {
    String body = mapper.writeValueAsString(validBody());
    String receipt = mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.evidenceId").isString())
        .andExpect(jsonPath("$.normalizedConfidenceScore").value(0.8))
        .andExpect(jsonPath("$.submittedAt").exists())
        .andExpect(jsonPath("$.acceptanceStatus").value("ACCEPTED"))
        .andReturn().getResponse().getContentAsString();
    String retry = mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertEquals(mapper.readTree(receipt), mapper.readTree(retry));
    assertEquals(1, store.findEvidenceByAnalysis("ana-test").size());
  }

  @ParameterizedTest
  @DisplayName("T1, C1 | An omitted required body field returns 400")
  @ValueSource(strings = {"requestId", "sourceId", "claim", "confidenceScore", "evidenceType"})
  void missingFieldsReturn400(String field) throws Exception {
    Map<String, Object> body = validBody();
    body.remove(field);
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
    assertTrue(store.findEvidenceByAnalysis("ana-test").isEmpty());
  }

  @ParameterizedTest
  @DisplayName("B2, B3, T1 | Invalid JSON or an invalid body returns 400")
  @ValueSource(strings = {"{}", "null", "{", "[]"})
  void invalidJsonOrBodyReturns400(String body) throws Exception {
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body))
        .andExpect(status().isBadRequest());
    assertTrue(store.findEvidenceByAnalysis("ana-test").isEmpty());
  }

  // AI-generated (Codex)
  @ParameterizedTest(name = "{0} | Invalid {1}")
  @DisplayName("C3, M5 | Reject invalid values in an otherwise valid JSON body")
  @CsvSource({"C3, confidenceScore, not-a-number", "M5, metadata, not-an-object"})
  void rejectsInvalidMemberTypes(String partition, String field, String value) throws Exception {
    Map<String, Object> body = validBody();
    body.put(field, value);
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsBytes(body))).andExpect(status().isBadRequest());
    assertTrue(store.findEvidenceByAnalysis("ana-test").isEmpty());
  }

  @Test
  @DisplayName("B2 | An omitted body returns 400")
  void missingBodyReturns400() throws Exception {
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("A2 | An unknown analysis returns 404")
  void unknownAnalysisReturns404() throws Exception {
    mvc.perform(post("/analyses/missing/evidence")
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(validBody()))).andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("A3 | A closed analysis returns 409")
  void closedAnalysisReturns409() throws Exception {
    store.findAnalysis("ana-test").orElseThrow().setStatus(AnalysisStatus.READY);
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(validBody()))).andExpect(status().isConflict());
    assertTrue(store.findEvidenceByAnalysis("ana-test").isEmpty());
  }

  @Test
  @DisplayName("R2, R3 | Incompatible retries and exact duplicates return 409")
  void duplicatesAndIncompatibleRetriesReturn409() throws Exception {
    Map<String, Object> body = validBody();
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body))).andExpect(status().isOk());
    body.put("requestId", "different-request");
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body))).andExpect(status().isConflict());
    body.put("requestId", "request-1");
    body.put("claim", "Reject the change");
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body))).andExpect(status().isConflict());
    assertEquals(1, store.findEvidenceByAnalysis("ana-test").size());
  }

  // AI-generated (Codex)
  @ParameterizedTest(name = "{displayName} [{0}, max {1}]")
  @DisplayName("T2, T3, T4 | Enforce each text field's inclusive maximum")
  @CsvSource({"requestId, 128", "sourceId, 128", "claim, 4096", "evidenceType, 64"})
  void validatesTextFieldLengths(String field, int limit) throws Exception {
    for (int length : new int[] {limit - 1, limit}) {
      Map<String, Object> body = validBody();
      body.put("requestId", "request-" + length);
      body.put("claim", "Boundary case " + length);
      body.put(field, "x".repeat(length));
      mvc.perform(post(ENDPOINT)
          .requestAttr(CLIENT_ATTRIBUTE, OWNER)
          .contentType(MediaType.APPLICATION_JSON)
          .content(mapper.writeValueAsBytes(body))).andExpect(status().isOk());
    }
    Map<String, Object> oversized = validBody();
    oversized.put(field, "x".repeat(limit + 1));
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsBytes(oversized))).andExpect(status().isBadRequest());
    assertEquals(2, store.findEvidenceByAnalysis("ana-test").size());
  }

  // AI-generated (Codex)
  @ParameterizedTest(name = "{0} | metadata size {1} bytes")
  @DisplayName("M2, M3, M4 | Measure compact metadata as UTF-8 bytes")
  @CsvSource({"M2, 8191, OK", "M3, 8192, OK", "M4, 8193, BAD_REQUEST"})
  void validatesMetadataByteLength(String partition, int bytes, HttpStatus expected)
      throws Exception {
    Map<String, Object> body = validBody();
    int overhead = "{\"note\":\"é\"}".getBytes(UTF_8).length;
    body.put("metadata", Map.of("note", "x".repeat(bytes - overhead) + "é"));
    mvc.perform(post(ENDPOINT)
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(body)))
        .andExpect(status().is(expected.value()));
    assertEquals(expected == HttpStatus.OK ? 1 : 0,
        store.findEvidenceByAnalysis("ana-test").size());
  }

  private static Map<String, Object> validBody() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestId", "request-1");
    body.put("sourceId", "reviewer-1");
    body.put("claim", "Accept the change");
    body.put("confidenceScore", 0.8);
    body.put("evidenceType", "review");
    return body;
  }
}
