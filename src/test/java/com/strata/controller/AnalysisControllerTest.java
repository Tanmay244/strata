package com.strata.controller;

import static com.strata.TestClients.CLIENT_ATTRIBUTE;
import static com.strata.TestClients.OWNER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.strata.common.GlobalExceptionHandler;
import com.strata.service.AnalysisService;
import com.strata.store.InMemoryStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * HTTP tests for Create Analysis request binding, using the real service and store. They cover how
 * the JSON body is read before the service validates it; see
 * docs/partitions/api/create-analysis.md. AI-generated (Claude Code).
 */
class AnalysisControllerTest {

  private static final String ENDPOINT = "/analyses";
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    AnalysisService service = new AnalysisService(new InMemoryStore());
    mvc =
        MockMvcBuilders.standaloneSetup(new AnalysisController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
  }

  @ParameterizedTest
  @DisplayName("B3 | Malformed JSON or a body that is not an object returns 400")
  @ValueSource(strings = {"{", "not-json", "[]", "\"text\""})
  void malformedBodyReturns400(String body) throws Exception {
    mvc.perform(post(ENDPOINT)
            .requestAttr(CLIENT_ATTRIBUTE, OWNER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("B2 | A missing body returns 400")
  void missingBodyReturns400() throws Exception {
    mvc.perform(post(ENDPOINT)
            .requestAttr(CLIENT_ATTRIBUTE, OWNER)
            .contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest());
  }

  @ParameterizedTest
  @DisplayName("M6 | A non-numeric minimumEvidenceCount returns 400")
  @ValueSource(strings = {"\"two\"", "true", "[]"})
  void nonNumericMinimumEvidenceCountReturns400(String value) throws Exception {
    mvc.perform(post(ENDPOINT)
            .requestAttr(CLIENT_ATTRIBUTE, OWNER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body(value)))
        .andExpect(status().isBadRequest());
  }

  // Characterization test: it records what the service does today, not a requirement. The default
  // JSON settings read 1.5 as the integer 1; whether to reject it is an open team question.
  @Test
  @DisplayName("M7 | A decimal minimumEvidenceCount is truncated today (1.5 becomes 1)")
  void decimalMinimumEvidenceCountIsTruncatedToday() throws Exception {
    mvc.perform(post(ENDPOINT)
            .requestAttr(CLIENT_ATTRIBUTE, OWNER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body("1.5")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.minimumEvidenceCount").value(1));
  }

  private static String body(String minimumEvidenceCount) {
    return "{\"requestId\":\"req-1\",\"topic\":\"topic\",\"minimumEvidenceCount\":"
        + minimumEvidenceCount
        + "}";
  }
}
