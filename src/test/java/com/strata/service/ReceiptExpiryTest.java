package com.strata.service;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.strata.dto.CreateAnalysisRequest;
import com.strata.dto.CreateAnalysisResponse;
import com.strata.store.InMemoryStore;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * What happens to a retry once its receipt has been purged. Partitions:
 * docs/partitions/units/IdempotencyReceipts.md.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class ReceiptExpiryTest {

  @Test
  @DisplayName("IR9 | After its receipt is purged, a requestId creates a new analysis")
  void requestIdIsNewAgainAfterItsReceiptIsPurged() {
    InMemoryStore store = new InMemoryStore();
    AnalysisService service = new AnalysisService(store);
    CreateAnalysisResponse first = service.createAnalysis(OWNER, request());

    assertEquals(1, store.purgeReceiptsBefore(Instant.now().plusSeconds(1)));
    CreateAnalysisResponse second = service.createAnalysis(OWNER, request());

    assertFalse(second.isReplayed());
    assertNotEquals(first.getAnalysisId(), second.getAnalysisId());
  }

  private static CreateAnalysisRequest request() {
    CreateAnalysisRequest request = new CreateAnalysisRequest();
    request.setRequestId("req-1");
    request.setTopic("Deploy v2.0?");
    return request;
  }
}
