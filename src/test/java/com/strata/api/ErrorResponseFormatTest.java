package com.strata.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.Iterator;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Every error the API returns has one body, {@code {"error": "<message>"}}, whichever endpoint or
 * layer produced it (finding L7, issue #39). Partition ids E1 to E15 are described in
 * docs/partitions/api/error-responses.md. AI-generated (Claude Code).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorResponseFormatTest {

  private static final String ANALYSES = "/analyses";

  @Autowired private TestRestTemplate http;
  private HttpHeaders token;

  @BeforeEach
  void registerClient() {
    var response = http.postForEntity("/clients", Map.of("name", "errors"), JsonNode.class);
    assertEquals(HttpStatus.CREATED, response.getStatusCode());
    token = new HttpHeaders();
    token.setBearerAuth(response.getBody().path("token").asText());
  }

  @Test
  @DisplayName("E1 | A missing token is 401 in the same format")
  void missingTokenIsUnauthorized() {
    var response = http.exchange(ANALYSES + "/ana-1/conflicts", HttpMethod.GET,
        new HttpEntity<>(new HttpHeaders()), JsonNode.class);

    assertError(response, HttpStatus.UNAUTHORIZED);
    assertEquals("Missing or invalid token", response.getBody().path("error").asText());
  }

  @Test
  @DisplayName("E2 | Create Analysis with a missing topic is 400")
  void createAnalysisInvalidInput() {
    var response = post(ANALYSES, Map.of("requestId", id()));

    assertError(response, HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("E3, E4 | Submit Evidence: unknown analysis is 404, invalid input is 400")
  void submitEvidenceErrors() {
    var unknown = post(ANALYSES + "/ana-missing/evidence", evidence("source-a"));
    assertError(unknown, HttpStatus.NOT_FOUND);
    assertEquals("Analysis does not exist", unknown.getBody().path("error").asText());

    String analysisId = createAnalysis();
    Map<String, Object> invalid = evidence("source-a");
    invalid.remove("claim");
    assertError(post(ANALYSES + "/" + analysisId + "/evidence", invalid), HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("E5, E6 | Compute Consensus: unknown analysis is 404, no evidence is 409")
  void computeConsensusErrors() {
    assertError(post(ANALYSES + "/ana-missing/consensus", null), HttpStatus.NOT_FOUND);

    String analysisId = createAnalysis();
    assertError(post(ANALYSES + "/" + analysisId + "/consensus", null), HttpStatus.CONFLICT);
  }

  @Test
  @DisplayName("E7, E8 | Detect Conflicts: bad threshold is 400, unknown analysis is 404")
  void detectConflictsErrors() {
    String analysisId = createAnalysis();

    assertError(get(ANALYSES + "/" + analysisId + "/conflicts?conflictThreshold=2"),
        HttpStatus.BAD_REQUEST);
    assertError(get(ANALYSES + "/ana-missing/conflicts"), HttpStatus.NOT_FOUND);
  }

  @Test
  @DisplayName("E9, E10 | Finalize Decision: unknown analysis is 404, no consensus is 422")
  void finalizeDecisionErrors() {
    Map<String, Object> body = Map.of("requestId", id(), "consensusResultId", "con-1");
    assertError(post(ANALYSES + "/ana-missing/decision", body), HttpStatus.NOT_FOUND);

    String analysisId = createAnalysis();
    assertError(post(ANALYSES + "/" + analysisId + "/decision", body),
        HttpStatus.UNPROCESSABLE_ENTITY);
  }

  @Test
  @DisplayName("E11 | Malformed JSON is 400")
  void malformedJsonIsBadRequest() {
    HttpHeaders headers = new HttpHeaders();
    headers.putAll(token);
    headers.setContentType(MediaType.APPLICATION_JSON);

    var response = http.exchange(ANALYSES, HttpMethod.POST, new HttpEntity<>("{not json", headers),
        JsonNode.class);

    assertError(response, HttpStatus.BAD_REQUEST);
  }

  // AI-generated (Claude Code): B2 for Finalize Decision, docs/partitions/api/finalize-decision.md.
  @Test
  @DisplayName("B2, E11 | Malformed JSON to Finalize Decision is 400")
  void malformedJsonOnFinalizeDecisionIsBadRequest() {
    String analysisId = createAnalysis();

    var response = http.exchange(ANALYSES + "/" + analysisId + "/decision", HttpMethod.POST,
        new HttpEntity<>("{not json", withJson(token)), JsonNode.class);

    assertError(response, HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("E12 | A wrong method is 405 and keeps the Allow header")
  void wrongMethodIsNotAllowed() {
    var response = get(ANALYSES);

    assertError(response, HttpStatus.METHOD_NOT_ALLOWED);
    assertNotNull(response.getHeaders().getAllow());
    assertTrue(response.getHeaders().getAllow().contains(HttpMethod.POST));
  }

  @Test
  @DisplayName("E13 | A wrong media type is 415")
  void wrongMediaTypeIsUnsupported() {
    HttpHeaders headers = new HttpHeaders();
    headers.putAll(token);
    headers.setContentType(MediaType.TEXT_PLAIN);

    var response = http.exchange(ANALYSES, HttpMethod.POST, new HttpEntity<>("hello", headers),
        JsonNode.class);

    assertError(response, HttpStatus.UNSUPPORTED_MEDIA_TYPE);
  }

  @Test
  @DisplayName("E14 | An unknown path is 404")
  void unknownPathIsNotFound() {
    assertError(get("/no/such/path"), HttpStatus.NOT_FOUND);
  }

  @ParameterizedTest(name = "Accept: {0}")
  @DisplayName("E16 | The error is the same JSON whatever Accept header the client sends")
  @ValueSource(strings = {"text/plain", "application/problem+json", "application/xml", "*/*"})
  void errorIsJsonForAnyAcceptHeader(String accept) {
    HttpHeaders headers = new HttpHeaders();
    headers.putAll(token);
    headers.set(HttpHeaders.ACCEPT, accept);

    var ownError = http.exchange(ANALYSES, HttpMethod.POST,
        new HttpEntity<>(Map.of("requestId", id()), headers), JsonNode.class);
    var springError = http.exchange(ANALYSES, HttpMethod.POST,
        new HttpEntity<>("{not json", withJson(headers)), JsonNode.class);

    assertError(ownError, HttpStatus.BAD_REQUEST);
    assertError(springError, HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("E15 | Register Client with no name is 400")
  void registerClientInvalidInput() {
    var response = http.postForEntity("/clients", Map.of(), JsonNode.class);

    assertError(response, HttpStatus.BAD_REQUEST);
  }

  /** The status is as expected and the body is exactly one non-blank text field, "error". */
  private static void assertError(ResponseEntity<JsonNode> response, HttpStatus expected) {
    assertEquals(expected, response.getStatusCode());
    assertTrue(
        MediaType.APPLICATION_JSON.isCompatibleWith(response.getHeaders().getContentType()),
        "Content-Type was " + response.getHeaders().getContentType());
    JsonNode body = response.getBody();
    assertNotNull(body);
    Iterator<String> fields = body.fieldNames();
    assertTrue(fields.hasNext());
    assertEquals("error", fields.next());
    assertFalse(fields.hasNext(), "Unexpected extra fields: " + body);
    assertTrue(body.path("error").isTextual());
    assertFalse(body.path("error").asText().isBlank());
  }

  private static HttpHeaders withJson(HttpHeaders base) {
    HttpHeaders headers = new HttpHeaders();
    headers.putAll(base);
    headers.setContentType(MediaType.APPLICATION_JSON);
    return headers;
  }

  private String createAnalysis() {
    var response = post(ANALYSES, Map.of("requestId", id(), "topic", "Deploy?"));
    assertEquals(HttpStatus.CREATED, response.getStatusCode());
    return response.getBody().path("analysisId").asText();
  }

  private ResponseEntity<JsonNode> post(String path, Object body) {
    return http.postForEntity(path, new HttpEntity<>(body, token), JsonNode.class);
  }

  private ResponseEntity<JsonNode> get(String path) {
    return http.exchange(path, HttpMethod.GET, new HttpEntity<>(token), JsonNode.class);
  }

  private static Map<String, Object> evidence(String sourceId) {
    return new HashMap<>(Map.of("requestId", id(), "sourceId", sourceId, "claim", "Approve",
        "confidenceScore", 0.8, "evidenceType", "review"));
  }

  private static String id() {
    return UUID.randomUUID().toString();
  }
}
