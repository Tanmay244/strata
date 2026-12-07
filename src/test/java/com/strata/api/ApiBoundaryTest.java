package com.strata.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

// AI-generated (Codex)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiBoundaryTest {

  private static final String CLIENTS = "/clients";
  private static final String ANALYSES = "/analyses";
  private static final String EVIDENCE = "/analyses/{id}/evidence";
  private static final String CONFLICTS = "/analyses/{id}/conflicts";
  private static final String CONSENSUS = "/analyses/{id}/consensus";
  private static final String DECISION = "/analyses/{id}/decision";

  @Autowired private TestRestTemplate client;
  private HttpHeaders authorization;

  @BeforeEach
  void registerWorkflowClient() {
    authorization = bearerHeaders(register("boundary-client"));
  }

  @ParameterizedTest(name = "{0} | name length {1}, padded={2}, returns {3}")
  @DisplayName("R1, R2, R3, R4, R5 | Register Client name boundary")
  @CsvSource({"R1, , false, BAD_REQUEST", "R2, 0, false, BAD_REQUEST",
      "R2, 0, true, BAD_REQUEST", "R3, 1, true, CREATED", "R3, 99, false, CREATED",
      "R4, 100, true, CREATED", "R5, 101, false, BAD_REQUEST"})
  void registerClientNameBoundary(
      String partition, Integer length, boolean padded, HttpStatus expected) {
    String name = length == null ? "" : "x".repeat(length);
    Map<String, String> request = length == null ? Map.of()
        : Map.of("name", padded ? "  " + name + "  " : name);
    var response = client.postForEntity(CLIENTS, request, JsonNode.class);
    if (expected == HttpStatus.BAD_REQUEST) {
      assertTrue(responseBody(response, expected).path("error").isTextual());
      return;
    }
    JsonNode registered = responseBody(response, HttpStatus.CREATED);
    requiredId(registered, "clientId");
    requiredId(registered, "token");
    assertEquals(name, registered.path("name").asText());
    Instant.parse(registered.path("createdAt").asText());
  }

  @ParameterizedTest(name = "{0} | Authorization={1} returns 401")
  @DisplayName("H1, H2, H3 | Reject missing, malformed, and unknown bearer credentials")
  @CsvSource({"H1,", "H2, Basic sample", "H2, Bearer", "H3, Bearer unregistered-token"})
  void rejectsInvalidAuthorization(String partition, String value) {
    HttpHeaders headers = new HttpHeaders();
    if (value != null) {
      headers.set(HttpHeaders.AUTHORIZATION, value);
    }
    var response = client.exchange(CONFLICTS, HttpMethod.GET, new HttpEntity<Void>(headers),
        JsonNode.class, "unknown-analysis");
    JsonNode error = responseBody(response, HttpStatus.UNAUTHORIZED);
    assertEquals("Bearer", response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE));
    assertEquals("Missing or invalid token", error.path("error").asText());
  }

  @Test
  @DisplayName("H4 | Two registered clients can each authenticate")
  void twoClientsCanAuthenticateIndependently() {
    JsonNode first = register("same-display-name");
    JsonNode second = register("same-display-name");
    assertFalse(requiredId(first, "clientId").equals(requiredId(second, "clientId")));
    assertFalse(requiredId(first, "token").equals(requiredId(second, "token")));
    for (JsonNode registration : new JsonNode[] {first, second}) {
      var request = new HttpEntity<>(analysisRequest(1), bearerHeaders(registration));
      var response = client.postForEntity(ANALYSES, request, JsonNode.class);
      assertEquals("OPEN", responseBody(response, HttpStatus.CREATED).path("status").asText());
    }
  }

  @ParameterizedTest(name = "{0} | minimumEvidenceCount={1} returns {2}")
  @DisplayName("A1, A2, A3, A4 | Create Analysis minimum evidence count")
  @CsvSource({"A1, , CREATED", "A2, 0, BAD_REQUEST", "A3, 1, CREATED", "A4, 2, CREATED"})
  void createAnalysisCountBoundary(String partition, Integer count, HttpStatus expected) {
    Map<String, Object> request = analysisRequest(count);
    var response = post(ANALYSES, request);
    if (expected == HttpStatus.BAD_REQUEST) {
      assertStatus(expected, response);
      request.put("minimumEvidenceCount", 1);
      response = post(ANALYSES, request);
    }
    JsonNode created = responseBody(response, HttpStatus.CREATED);
    requiredId(created, "analysisId");
    assertEquals("OPEN", created.path("status").asText());
    assertEquals(count == null || count == 0 ? 1 : count,
        created.path("minimumEvidenceCount").asInt(-1));
  }

  @ParameterizedTest(name = "{0} | confidenceScore={1} returns {2}")
  @DisplayName("E1, E2, E3, E4, E5 | Submit Evidence confidence range")
  @CsvSource({"E1, -0.01, BAD_REQUEST", "E2, 0, OK", "E3, 0.01, OK", "E3, 0.99, OK",
      "E4, 1, OK", "E5, 1.01, BAD_REQUEST"})
  void submitEvidenceConfidenceBoundary(String partition, double score, HttpStatus expected) {
    String analysisId = openAnalysis(1);
    Map<String, Object> request = evidenceRequest("reviewer-a", "Approve", score);
    var response = post(EVIDENCE, request, analysisId);

    double acceptedScore = score;
    if (expected == HttpStatus.BAD_REQUEST) {
      assertStatus(expected, response);
      assertStatus(HttpStatus.CONFLICT, postConsensus(analysisId));
      acceptedScore = 0.5;
      request.put("confidenceScore", acceptedScore);
      response = post(EVIDENCE, request, analysisId);
    }
    JsonNode receipt = responseBody(response, HttpStatus.OK);
    requiredId(receipt, "evidenceId");
    assertEquals("ACCEPTED", receipt.path("acceptanceStatus").asText());
    assertEquals(acceptedScore, receipt.path("normalizedConfidenceScore").asDouble(-1), 1e-9);
    var retry = post(EVIDENCE, request, analysisId);
    assertEquals(receipt, responseBody(retry, HttpStatus.OK));
  }

  @ParameterizedTest(name = "{0} | conflictThreshold={1} returns {2}")
  @DisplayName("F1, F2, F3, F4, F5 | Detect Conflicts threshold")
  @CsvSource({"F1, , OK, 0", "F2, -0.01, BAD_REQUEST, 0", "F2, 1.01, BAD_REQUEST, 0",
      "F2, '', BAD_REQUEST, 0", "F2, NaN, BAD_REQUEST, 0", "F3, 0, OK, 1", "F3, 0.49, OK, 1",
      "F4, 0.5, OK, 1", "F5, 0.51, OK, 0", "F5, 1, OK, 0"})
  void detectConflictsThresholdBoundary(
      String partition, String threshold, HttpStatus expected, int pairs) {
    String analysisId = analysisWithOpposingEvidence();
    var request = new HttpEntity<Void>(authorization);
    var response = threshold == null
        ? client.exchange(CONFLICTS, HttpMethod.GET, request, JsonNode.class, analysisId)
        : client.exchange(CONFLICTS + "?conflictThreshold={threshold}", HttpMethod.GET, request,
            JsonNode.class, analysisId, threshold);
    if (expected != HttpStatus.OK) {
      assertStatus(expected, response);
      return;
    }
    JsonNode report = responseBody(response, HttpStatus.OK);
    for (String field : new String[] {
        "conflictingSourcePairs", "conflictSeverityScores", "conflictingClaims"}) {
      assertTrue(report.path(field).isArray(), () -> "Expected an array at " + field);
      assertEquals(pairs, report.path(field).size(), field);
    }
    if (pairs == 1) {
      assertEquals(0.5, report.path("conflictSeverityScores").get(0).asDouble(-1), 1e-9);
    }
  }

  @ParameterizedTest(name = "{0} | {1} accepted records returns {2}")
  @DisplayName("C1, C2, C3 | Compute Consensus minimum evidence count")
  @CsvSource({"C1, 1, CONFLICT", "C2, 2, OK", "C3, 3, OK"})
  void computeConsensusCountBoundary(String partition, int count, HttpStatus expected) {
    String analysisId = openAnalysis(2);
    for (int i = 0; i < count; i++) {
      submitEvidence(analysisId, "reviewer-" + i, "Approve", 0.75);
    }
    var response = postConsensus(analysisId);
    if (expected == HttpStatus.CONFLICT) {
      assertStatus(expected, response);
      submitEvidence(analysisId, "reviewer-retry", "Approve", 0.75);
      response = postConsensus(analysisId);
    }
    JsonNode result = responseBody(response, HttpStatus.OK);
    requiredId(result, "consensusResultId");
    assertEquals("Approve", result.path("consensusClaim").asText());
    assertEquals(0.75, result.path("consensusConfidenceScore").asDouble(-1), 1e-9);
    assertEquals(Math.max(2, count), result.path("evidenceCount").asInt(-1));
    assertEquals(result, responseBody(postConsensus(analysisId), HttpStatus.OK));
  }

  @ParameterizedTest(name = "{0} | minimumConfidenceThreshold={1} returns {2}")
  @DisplayName("D1, D2, D3, D4, D5 | Finalize Decision threshold")
  @CsvSource({"D1, , OK", "D2, -0.01, BAD_REQUEST", "D2, 1.01, BAD_REQUEST", "D3, 0, OK",
      "D3, 0.5624, OK", "D4, 0.5625, OK", "D5, 0.5626, UNPROCESSABLE_ENTITY",
      "D5, 1, UNPROCESSABLE_ENTITY"})
  void finalizeDecisionThresholdBoundary(String partition, Double threshold, HttpStatus expected) {
    String analysisId = analysisWithOpposingEvidence();
    JsonNode consensus = responseBody(postConsensus(analysisId), HttpStatus.OK);
    assertEquals(0.5625, consensus.path("consensusConfidenceScore").asDouble(-1), 1e-9);
    Map<String, Object> request = new HashMap<>(Map.of(
        "requestId", UUID.randomUUID().toString(),
        "consensusResultId", requiredId(consensus, "consensusResultId")));
    if (threshold != null) {
      request.put("minimumConfidenceThreshold", threshold);
    }

    var response = post(DECISION, request, analysisId);
    if (expected != HttpStatus.OK) {
      assertStatus(expected, response);
      request.put("minimumConfidenceThreshold", 0.5625);
      response = post(DECISION, request, analysisId);
    }
    JsonNode finalized = responseBody(response, HttpStatus.OK);
    requiredId(finalized, "decisionId");
    assertEquals("FINALIZED", finalized.path("analysisStatus").asText());
    assertEquals("Approve", finalized.path("finalDecision").asText());
    assertEquals(0.5625, finalized.path("confidenceScore").asDouble(-1), 1e-9);
  }

  private String openAnalysis(int minimumEvidenceCount) {
    var response = post(ANALYSES, analysisRequest(minimumEvidenceCount));
    return requiredId(responseBody(response, HttpStatus.CREATED), "analysisId");
  }

  private String analysisWithOpposingEvidence() {
    String analysisId = openAnalysis(2);
    submitEvidence(analysisId, "reviewer-a", "Approve", 0.75);
    submitEvidence(analysisId, "reviewer-b", "Reject", 0.25);
    return analysisId;
  }

  private void submitEvidence(String analysisId, String sourceId, String claim, double score) {
    var response = post(EVIDENCE, evidenceRequest(sourceId, claim, score), analysisId);
    assertStatus(HttpStatus.OK, response);
  }

  private ResponseEntity<JsonNode> postConsensus(String analysisId) {
    return post(CONSENSUS, null, analysisId);
  }

  private ResponseEntity<JsonNode> post(String path, Object body, Object... uriVariables) {
    return client.postForEntity(path, new HttpEntity<>(body, authorization),
        JsonNode.class, uriVariables);
  }

  private JsonNode register(String name) {
    return responseBody(client.postForEntity(CLIENTS, Map.of("name", name), JsonNode.class),
        HttpStatus.CREATED);
  }

  private static HttpHeaders bearerHeaders(JsonNode registration) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(requiredId(registration, "token"));
    return headers;
  }

  private static Map<String, Object> analysisRequest(Integer minimumEvidenceCount) {
    Map<String, Object> request = new HashMap<>(Map.of(
        "requestId", UUID.randomUUID().toString(), "topic", "Deploy this release?"));
    if (minimumEvidenceCount != null) {
      request.put("minimumEvidenceCount", minimumEvidenceCount);
    }
    return request;
  }

  private static Map<String, Object> evidenceRequest(String sourceId, String claim, double score) {
    return new HashMap<>(Map.of("requestId", UUID.randomUUID().toString(), "sourceId", sourceId,
        "claim", claim, "confidenceScore", score, "evidenceType", "review"));
  }

  private static void assertStatus(HttpStatus expected, ResponseEntity<JsonNode> response) {
    assertEquals(expected, response.getStatusCode());
  }

  private static JsonNode responseBody(ResponseEntity<JsonNode> response, HttpStatus expected) {
    assertStatus(expected, response);
    assertNotNull(response.getBody());
    return response.getBody();
  }

  private static String requiredId(JsonNode body, String field) {
    assertTrue(body.path(field).isTextual(), () -> "Expected a string ID: " + field);
    String id = body.path(field).asText();
    assertFalse(id.isBlank(), () -> "Expected a populated ID: " + field);
    return id;
  }
}
