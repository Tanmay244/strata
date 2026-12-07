package com.strata.controller;

import static com.strata.TestClients.CLIENT_ATTRIBUTE;
import static com.strata.TestClients.OWNER;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.strata.auth.TokenAuthFilter;
import com.strata.dto.DetectConflictsResponse;
import com.strata.service.ConflictService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** HTTP contract tests for Detect Conflicts. Threshold cases are AI-assisted. */
// The token filter is excluded: this test isolates HTTP binding and serialization. The filter has
// its own tests (TokenAuthFilterTest, ClientAuthIntegrationTest).
@WebMvcTest(
    controllers = ConflictController.class,
    excludeFilters =
        @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = TokenAuthFilter.class))
class ConflictControllerTest {

  @Autowired
  private MockMvc mvc;

  @MockBean
  private ConflictService service;

  @Test
  @DisplayName("P1 | omitted threshold uses the default")
  void omittedThresholdIsPassedToServiceAndConflictReportIsSerialized() throws Exception {
    // Isolate HTTP binding and serialization; the service tests own the scoring calculation.
    when(service.detectConflicts(OWNER, "ana-1", null)).thenReturn(new DetectConflictsResponse(
        List.of(List.of("agent-a", "agent-b")), List.of(0.8),
        List.of(List.of("APPROVE", "REJECT"))));

    mvc.perform(get("/analyses/ana-1/conflicts").requestAttr(CLIENT_ATTRIBUTE, OWNER))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(content().json("""
            {"conflictingSourcePairs":[["agent-a","agent-b"]],
             "conflictSeverityScores":[0.8],
             "conflictingClaims":[["APPROVE","REJECT"]]}
            """, true));

    verify(service).detectConflicts(OWNER, "ana-1", null);
  }

  @ParameterizedTest(name = "{displayName} [{arguments}]")
  @CsvSource({"0, 0.0", "1, 1.0", ".5, 0.5", "+0.5, 0.5", "-0.0, 0.0"})
  @DisplayName("P2 | decimal values at and between the endpoints bind to a number")
  void acceptsDecimalThreshold(String threshold, double expected) throws Exception {
    when(service.detectConflicts(OWNER, "ana-1", expected)).thenReturn(new DetectConflictsResponse(
        List.of(), List.of(), List.of()));

    mvc.perform(get("/analyses/ana-1/conflicts")
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .param("conflictThreshold", threshold))
        .andExpect(status().isOk());

    verify(service).detectConflicts(OWNER, "ana-1", expected);
  }

  @ParameterizedTest(name = "{displayName} [{arguments}]")
  @ValueSource(strings = {"", "+", "0.", "0..5", " 0.5 ", "0.5d", "0.5f", "0x1.0p-1", "5e-1",
      "-0.01", "1.00000000000000001"})
  @DisplayName("P3 | malformed or out-of-range thresholds return 400")
  void rejectsInvalidThreshold(String threshold) throws Exception {
    mvc.perform(get("/analyses/ana-1/conflicts")
        .requestAttr(CLIENT_ATTRIBUTE, OWNER)
        .param("conflictThreshold", threshold))
        .andExpect(status().isBadRequest());
  }
}
