package com.strata.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * HTTP tests with two registered clients on the real application: request ids are scoped per
 * client and an analysis belongs to its creator (issue #35). Partition ids are described in
 * docs/design/0002-per-client-scoping.md. AI-generated (Claude Code).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClientScopingApiTest {

  private static final String ANALYSES = "/analyses";

  @Autowired private TestRestTemplate http;
  private HttpHeaders alice;
  private HttpHeaders daniel;

  @BeforeEach
  void registerTwoClients() {
    alice = bearer(register("alice"));
    daniel = bearer(register("daniel"));
  }

  @ParameterizedTest(name = "{0} returns 404 for a client that does not own the analysis")
  @DisplayName("O2 | Another client gets 404 on each operation, same as an unknown id")
  @ValueSource(strings = {"evidence", "conflicts", "consensus", "decision"})
  void strangerGetsTheSameAnswerAsForAnUnknownId(String operation) {
    String analysisId = createAnalysis(alice, UUID.randomUUID().toString(), "Deploy?");

    ResponseEntity<JsonNode> stranger = call(daniel, operation, analysisId);
    ResponseEntity<JsonNode> unknown = call(daniel, operation, "ana-does-not-exist");

    assertEquals(HttpStatus.NOT_FOUND, stranger.getStatusCode());
    assertEquals(HttpStatus.NOT_FOUND, unknown.getStatusCode());
    assertEquals(
        message(unknown).replace("ana-does-not-exist", analysisId), message(stranger));
  }

  @Test
  @DisplayName("S1, S2 | Same requestId from two clients makes two analyses; a replay is 200")
  void sameRequestIdIsScopedToTheClient() {
    String requestId = UUID.randomUUID().toString();

    var first = post(alice, ANALYSES, createBody(requestId, "Deploy?"));
    var second = post(daniel, ANALYSES, createBody(requestId, "Deploy?"));

    assertEquals(HttpStatus.CREATED, first.getStatusCode());
    assertEquals(HttpStatus.CREATED, second.getStatusCode());
    assertNotEquals(id(first), id(second));
    var replay = post(alice, ANALYSES, createBody(requestId, "Deploy?"));
    assertEquals(HttpStatus.OK, replay.getStatusCode());
    assertEquals(id(first), id(replay));
  }

  @Test
  @DisplayName("S3 | The same client reusing a requestId with a different body gets 409")
  void sameClientDifferentBodyIsRejected() {
    String requestId = UUID.randomUUID().toString();
    post(alice, ANALYSES, createBody(requestId, "Deploy?"));

    var conflict = post(alice, ANALYSES, createBody(requestId, "Another topic"));

    assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
  }

  @Test
  @DisplayName("O4, S5 | A stranger's rejected finalize leaves the owner's analysis usable")
  void ownerKeepsWorkingAfterStrangerIsRejected() {
    String analysisId = createAnalysis(alice, UUID.randomUUID().toString(), "Deploy?");
    submit(alice, analysisId, "source-a", "Approve");
    submit(alice, analysisId, "source-b", "Approve");
    String consensusId = id(post(alice, ANALYSES + "/" + analysisId + "/consensus", null),
        "consensusResultId");
    String sharedRequestId = UUID.randomUUID().toString();

    var denied = post(daniel, ANALYSES + "/" + analysisId + "/decision",
        decisionBody(sharedRequestId, consensusId));
    var accepted = post(alice, ANALYSES + "/" + analysisId + "/decision",
        decisionBody(sharedRequestId, consensusId));

    assertEquals(HttpStatus.NOT_FOUND, denied.getStatusCode());
    assertEquals(HttpStatus.OK, accepted.getStatusCode());
    assertEquals("FINALIZED", accepted.getBody().path("analysisStatus").asText());
  }

  // AI-assisted coverage for the evidence and decision receipt partitions in #56.
  @Test
  @DisplayName("S4, S5 | Clients can reuse the same evidence and decision request IDs")
  void sameEvidenceAndDecisionRequestIdsAreScopedToTheClient() {
    String aliceAnalysis = createAnalysis(alice, UUID.randomUUID().toString(), "Deploy A?");
    String danielAnalysis = createAnalysis(daniel, UUID.randomUUID().toString(), "Deploy B?");
    String evidenceRequestId = UUID.randomUUID().toString();
    String decisionRequestId = UUID.randomUUID().toString();

    var aliceEvidence = submitAndReplay(alice, aliceAnalysis, evidenceRequestId, "Approve");
    var danielEvidence = submitAndReplay(daniel, danielAnalysis, evidenceRequestId, "Reject");
    assertNotEquals(id(aliceEvidence, "evidenceId"), id(danielEvidence, "evidenceId"));

    var aliceDecision = finalizeAndReplay(alice, aliceAnalysis, decisionRequestId);
    var danielDecision = finalizeAndReplay(daniel, danielAnalysis, decisionRequestId);
    assertNotEquals(id(aliceDecision, "decisionId"), id(danielDecision, "decisionId"));
    assertEquals("Approve", aliceDecision.getBody().path("finalDecision").asText());
    assertEquals("Reject", danielDecision.getBody().path("finalDecision").asText());
  }

  private ResponseEntity<JsonNode> submitAndReplay(
      HttpHeaders caller, String analysisId, String requestId, String claim) {
    String path = ANALYSES + "/" + analysisId + "/evidence";
    var body = evidenceBody(requestId, "reviewer", claim);
    var first = post(caller, path, body);
    var replay = post(caller, path, body);
    assertEquals(HttpStatus.OK, first.getStatusCode());
    assertEquals(HttpStatus.OK, replay.getStatusCode());
    assertEquals(first.getBody(), replay.getBody());
    return first;
  }

  private ResponseEntity<JsonNode> finalizeAndReplay(
      HttpHeaders caller, String analysisId, String requestId) {
    String path = ANALYSES + "/" + analysisId;
    var consensus = post(caller, path + "/consensus", null);
    assertEquals(HttpStatus.OK, consensus.getStatusCode());
    var body = decisionBody(requestId, id(consensus, "consensusResultId"));
    var first = post(caller, path + "/decision", body);
    var replay = post(caller, path + "/decision", body);
    assertEquals(HttpStatus.OK, first.getStatusCode());
    assertEquals(HttpStatus.OK, replay.getStatusCode());
    assertEquals(first.getBody(), replay.getBody());
    return first;
  }

  private ResponseEntity<JsonNode> call(HttpHeaders who, String operation, String analysisId) {
    String path = ANALYSES + "/" + analysisId + "/" + operation;
    if ("conflicts".equals(operation)) {
      return http.exchange(path, HttpMethod.GET, new HttpEntity<>(who), JsonNode.class);
    }
    Object body = switch (operation) {
      case "evidence" -> evidenceBody(UUID.randomUUID().toString(), "source-x", "Approve");
      case "decision" -> decisionBody(UUID.randomUUID().toString(), "con-1");
      default -> null;
    };
    return post(who, path, body);
  }

  private String createAnalysis(HttpHeaders who, String requestId, String topic) {
    return id(post(who, ANALYSES, createBody(requestId, topic)));
  }

  private void submit(HttpHeaders who, String analysisId, String sourceId, String claim) {
    var response = post(who, ANALYSES + "/" + analysisId + "/evidence",
        evidenceBody(UUID.randomUUID().toString(), sourceId, claim));
    assertEquals(HttpStatus.OK, response.getStatusCode());
  }

  private ResponseEntity<JsonNode> post(HttpHeaders who, String path, Object body) {
    return http.postForEntity(path, new HttpEntity<>(body, who), JsonNode.class);
  }

  private JsonNode register(String name) {
    var response = http.postForEntity("/clients", Map.of("name", name), JsonNode.class);
    assertEquals(HttpStatus.CREATED, response.getStatusCode());
    return response.getBody();
  }

  private static HttpHeaders bearer(JsonNode registration) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(registration.path("token").asText());
    return headers;
  }

  private static String id(ResponseEntity<JsonNode> response) {
    return id(response, "analysisId");
  }

  private static String id(ResponseEntity<JsonNode> response, String field) {
    assertNotNull(response.getBody());
    return response.getBody().path(field).asText();
  }

  /** The human-readable error text, whichever field the response uses for it. */
  private static String message(ResponseEntity<JsonNode> response) {
    JsonNode body = response.getBody();
    assertNotNull(body);
    return body.hasNonNull("error") ? body.path("error").asText() : body.path("detail").asText();
  }

  private static Map<String, Object> createBody(String requestId, String topic) {
    return new HashMap<>(Map.of("requestId", requestId, "topic", topic));
  }

  private static Map<String, Object> evidenceBody(String requestId, String source, String claim) {
    return new HashMap<>(Map.of("requestId", requestId, "sourceId", source, "claim", claim,
        "confidenceScore", 0.8, "evidenceType", "review"));
  }

  private static Map<String, Object> decisionBody(String requestId, String consensusResultId) {
    return new HashMap<>(Map.of("requestId", requestId, "consensusResultId", consensusResultId));
  }
}
