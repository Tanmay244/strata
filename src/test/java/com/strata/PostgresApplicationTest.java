package com.strata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.strata.store.ClientStore;
import com.strata.store.JdbcClientStore;
import com.strata.store.JdbcStrataStore;
import com.strata.store.StrataStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The whole application on the {@code postgres} profile, as it runs in Docker Compose or the
 * cloud: Spring wiring, Flyway on startup, the bearer-token filter, all five endpoints and both
 * Postgres stores. Integrates with: Postgres 16, Flyway, the Postgres JDBC driver, Spring MVC.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
@EnabledIf("com.strata.PostgresTestDatabase#isAvailable")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("postgres")
class PostgresApplicationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper mapper;
  @Autowired private StrataStore store;
  @Autowired private ClientStore clients;
  @Autowired private JdbcClient jdbc;

  private String token;

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", PostgresTestDatabase::url);
    registry.add("spring.datasource.username", PostgresTestDatabase::user);
    registry.add("spring.datasource.password", PostgresTestDatabase::password);
  }

  @BeforeEach
  void registerClient() throws Exception {
    PostgresTestDatabase.empty();
    token = json(mvc.perform(post("/clients")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"postgres-it\"}"))
        .andExpect(status().isCreated())).get("token").asText();
  }

  @Test
  void postgresProfileWiresThePostgresStores() {
    assertInstanceOf(JdbcStrataStore.class, store);
    assertInstanceOf(JdbcClientStore.class, clients);
  }

  @Test
  void flywayAppliedTheSchemaOnStartup() {
    String version = jdbc.sql(
            "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC")
        .query(String.class).list().get(0);

    assertEquals("1", version);
  }

  @Test
  void fullWorkflowPersistsEveryRecord() throws Exception {
    String analysisId = json(call(post("/analyses"),
        "{\"requestId\":\"req-1\",\"topic\":\"Deploy v2.0?\",\"minimumEvidenceCount\":2}")
        .andExpect(status().isCreated())).get("analysisId").asText();
    submit(analysisId, evidence("ev-1", "agent-a", "APPROVE", 0.9))
        .andExpect(status().isOk());
    submit(analysisId, evidence("ev-2", "agent-b", "REJECT", 0.6))
        .andExpect(status().isOk());
    mvc.perform(get("/analyses/" + analysisId + "/conflicts")
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.conflictingClaims[0][1]").value("REJECT"));
    String consensusId = json(call(post("/analyses/" + analysisId + "/consensus"), "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.consensusClaim").value("APPROVE")))
        .get("consensusResultId").asText();

    call(post("/analyses/" + analysisId + "/decision"),
        "{\"requestId\":\"dec-1\",\"consensusResultId\":\"" + consensusId + "\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.analysisStatus").value("FINALIZED"))
        .andExpect(jsonPath("$.supportingEvidenceIds.length()").value(2));

    assertEquals(1, count("analyses"));
    assertEquals(2, count("evidence"));
    assertEquals(1, count("consensus_results"));
    assertEquals(1, count("final_decisions"));
    assertEquals(4, count("idempotency_receipts"));
  }

  @Test
  void evidenceAfterFinalizeIsRejected() throws Exception {
    String analysisId = json(call(post("/analyses"),
        "{\"requestId\":\"req-1\",\"topic\":\"Deploy?\"}")).get("analysisId").asText();
    submit(analysisId, evidence("ev-1", "agent-a", "APPROVE", 0.9));
    String consensusId = json(call(post("/analyses/" + analysisId + "/consensus"), ""))
        .get("consensusResultId").asText();
    call(post("/analyses/" + analysisId + "/decision"),
        "{\"requestId\":\"dec-1\",\"consensusResultId\":\"" + consensusId + "\"}");

    submit(analysisId, evidence("ev-9", "agent-z", "APPROVE", 0.5))
        .andExpect(status().isConflict());
  }

  @Test
  void replayIsAnsweredFromTheStoredReceipt() throws Exception {
    String body = "{\"requestId\":\"req-1\",\"topic\":\"Deploy v2.0?\"}";
    String first = json(call(post("/analyses"), body)).get("analysisId").asText();

    call(post("/analyses"), body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.analysisId").value(first));
    call(post("/analyses"), "{\"requestId\":\"req-1\",\"topic\":\"Other\"}")
        .andExpect(status().isConflict());
    assertEquals(1, count("analyses"));
  }

  @Test
  void unknownTokenIsRejectedAgainstTheDatabase() throws Exception {
    mvc.perform(post("/analyses")
            .header("Authorization", "Bearer not-a-real-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"requestId\":\"req-1\",\"topic\":\"Deploy?\"}"))
        .andExpect(status().isUnauthorized());
  }

  private ResultActions call(MockHttpServletRequestBuilder request, String body)
      throws Exception {
    return mvc.perform(request
        .header("Authorization", "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body));
  }

  private ResultActions submit(String analysisId, String body) throws Exception {
    return call(post("/analyses/" + analysisId + "/evidence"), body);
  }

  private JsonNode json(ResultActions result) throws Exception {
    return mapper.readTree(result.andReturn().getResponse().getContentAsString());
  }

  private int count(String table) {
    return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
  }

  private static String evidence(String requestId, String source, String claim, double score) {
    return String.format(
        "{\"requestId\":\"%s\",\"sourceId\":\"%s\",\"claim\":\"%s\","
            + "\"confidenceScore\":%s,\"evidenceType\":\"review\"}",
        requestId, source, claim, score);
  }
}
