package com.strata.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.JsonNode;
import com.strata.PostgresTestDatabase;
import com.strata.StrataApplication;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Exercises the live HTTP API across application restarts with the same PostgreSQL store. */
// AI-assisted draft for #31 and #56.
@EnabledIf("com.strata.PostgresTestDatabase#isAvailable")
class ApiPostgresRestartTest {

  @Test
  @DisplayName("P1, P2, P3 | Reuse the token, stored evidence and write receipts after a restart")
  void persistsWorkflowAndReplaysAcrossServiceRestart() {
    PostgresTestDatabase.empty();
    String key = UUID.randomUUID().toString();
    var create = Map.of("requestId", key + "-analysis", "topic", "Retain these records",
        "minimumEvidenceCount", 2);
    var firstEvidence = evidence(key + "-evidence-1", "reviewer-a", "Approve", 0.8);
    var secondEvidence = evidence(key + "-evidence-2", "reviewer-b", "Reject", 0.4);
    HttpHeaders credentials = new HttpHeaders();
    String analysisId;
    String analysisPath;
    JsonNode firstReceipt;
    JsonNode secondReceipt;
    JsonNode decision;
    Map<String, String> finalize;

    try (var server = startPostgresService()) {
      TestRestTemplate client = httpClient(server);
      JsonNode registration = expect(client.postForEntity("/clients", Map.of("name", "restart"),
          JsonNode.class), HttpStatus.CREATED);
      credentials.setBearerAuth(registration.path("token").asText());
      JsonNode analysis = expect(post(client, credentials, "/analyses", create),
          HttpStatus.CREATED);
      analysisId = analysis.path("analysisId").asText();
      analysisPath = "/analyses/" + analysisId;
      firstReceipt = expect(post(client, credentials, analysisPath + "/evidence", firstEvidence),
          HttpStatus.OK);
      secondReceipt = expect(post(client, credentials, analysisPath + "/evidence", secondEvidence),
          HttpStatus.OK);
      JsonNode consensus = expect(post(client, credentials, analysisPath + "/consensus", null),
          HttpStatus.OK);
      assertEquals(2, consensus.path("evidenceCount").asInt());
      finalize = Map.of("requestId", key + "-decision", "consensusResultId",
          consensus.path("consensusResultId").asText());
      decision = expect(post(client, credentials, analysisPath + "/decision", finalize),
          HttpStatus.OK);
      assertEquals("FINALIZED", decision.path("analysisStatus").asText());
    }

    try (var server = startPostgresService()) {
      TestRestTemplate client = httpClient(server);
      JsonNode conflicts = expect(client.exchange(analysisPath + "/conflicts?conflictThreshold=0.5",
          HttpMethod.GET, new HttpEntity<Void>(credentials), JsonNode.class), HttpStatus.OK);
      assertEquals("reviewer-a", conflicts.path("conflictingSourcePairs").path(0).path(0).asText());
      assertEquals("reviewer-b", conflicts.path("conflictingSourcePairs").path(0).path(1).asText());

      JsonNode replay = expect(post(client, credentials, "/analyses", create), HttpStatus.OK);
      assertEquals(analysisId, replay.path("analysisId").asText());
      assertEquals("FINALIZED", replay.path("status").asText());
      assertEquals(firstReceipt, expect(post(client, credentials, analysisPath + "/evidence",
          firstEvidence), HttpStatus.OK));
      assertEquals(secondReceipt, expect(post(client, credentials, analysisPath + "/evidence",
          secondEvidence), HttpStatus.OK));
      assertEquals(decision, expect(post(client, credentials, analysisPath + "/decision", finalize),
          HttpStatus.OK));
    }
  }

  private static ServletWebServerApplicationContext startPostgresService() {
    var application = new SpringApplicationBuilder(StrataApplication.class).profiles("postgres");
    return (ServletWebServerApplicationContext) application.run(
        "--server.port=0", "--server.address=127.0.0.1",
        "--spring.datasource.url=" + PostgresTestDatabase.url(),
        "--spring.datasource.username=" + PostgresTestDatabase.user(),
        "--spring.datasource.password=" + PostgresTestDatabase.password());
  }

  private static TestRestTemplate httpClient(ServletWebServerApplicationContext server) {
    return new TestRestTemplate(new RestTemplateBuilder()
        .rootUri("http://127.0.0.1:" + server.getWebServer().getPort()));
  }

  private static Map<String, Object> evidence(
      String requestId, String source, String claim, double confidence) {
    return Map.of("requestId", requestId, "sourceId", source, "claim", claim,
        "confidenceScore", confidence, "evidenceType", "review");
  }

  private static ResponseEntity<JsonNode> post(
      TestRestTemplate client, HttpHeaders headers, String path, Object body) {
    return client.postForEntity(path, new HttpEntity<>(body, headers), JsonNode.class);
  }

  private static JsonNode expect(ResponseEntity<JsonNode> response, HttpStatus status) {
    assertEquals(status, response.getStatusCode());
    assertNotNull(response.getBody());
    assertFalse(response.getBody().isNull());
    return response.getBody();
  }
}
