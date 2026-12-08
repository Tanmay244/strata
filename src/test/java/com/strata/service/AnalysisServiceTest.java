package com.strata.service;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.strata.common.ConflictException;
import com.strata.common.InvalidRequestException;
import com.strata.dto.CreateAnalysisRequest;
import com.strata.dto.CreateAnalysisResponse;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.store.InMemoryStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

// AI-assisted; see docs/m2-ai-usage.md.
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnalysisServiceTest {

  // A spy on a real store: the service needs real receipts and transactions, and the tests can
  // still stub reads and verify saves. Changed from a mock for W2 (#31), AI-assisted (Claude Code).
  @Spy private InMemoryStore store = new InMemoryStore();

  private AnalysisService service;

  @BeforeEach
  void setUp() {
    service = new AnalysisService(store);
  }

  private static CreateAnalysisRequest request(String requestId, String topic, Integer min) {
    CreateAnalysisRequest request = new CreateAnalysisRequest();
    request.setRequestId(requestId);
    request.setTopic(topic);
    request.setDescription("desc");
    request.setMinimumEvidenceCount(min);
    return request;
  }

  @Test
  void createsOpenAnalysis() {
    CreateAnalysisResponse response = service.createAnalysis(OWNER, request("req-1", "topic", 3));

    assertEquals("ana-1", response.getAnalysisId());
    assertEquals(AnalysisStatus.OPEN, response.getStatus());
    assertEquals(3, response.getMinimumEvidenceCount());
    assertNotNull(response.getCreatedAt());
    assertFalse(response.isReplayed());

    ArgumentCaptor<Analysis> saved = ArgumentCaptor.forClass(Analysis.class);
    verify(store).saveAnalysis(saved.capture());
    assertEquals("topic", saved.getValue().getTopic());
    assertEquals("desc", saved.getValue().getDescription());
    assertEquals("req-1", saved.getValue().getRequestId());
  }

  @Test
  void defaultsMinimumEvidenceCountToOne() {
    CreateAnalysisResponse response = service.createAnalysis(
        OWNER, request("req-1", "topic", null));

    assertEquals(1, response.getMinimumEvidenceCount());
  }

  // AI-generated (Claude Code): tests for finding L2, requestId reuse with a different body.
  // Partitions for a repeated requestId: R1 identical body (replay, 200),
  // R2 different topic (409), R3 different description (409), R4 different
  // minimumEvidenceCount (409), R5 omitted minimum vs explicit default 1 (same, replay).
  @Test
  void repeatedRequestIdWithSameBodyReturnsOriginalWithoutCreating() {
    CreateAnalysisResponse first = service.createAnalysis(OWNER, request("req-1", "topic", 2));
    CreateAnalysisResponse second = service.createAnalysis(OWNER, request("req-1", "topic", 2));

    assertEquals(first.getAnalysisId(), second.getAnalysisId());
    assertEquals(first.getCreatedAt(), second.getCreatedAt());
    assertEquals(2, second.getMinimumEvidenceCount());
    assertTrue(second.isReplayed());
    verify(store, times(1)).saveAnalysis(any(Analysis.class));
  }

  @Test
  void repeatedRequestIdWithDifferentTopicIsRejected() {
    service.createAnalysis(OWNER, request("req-1", "topic", 2));

    assertThrows(
        ConflictException.class, () -> service.createAnalysis(OWNER, request("req-1", "other", 2)));
    verify(store, times(1)).saveAnalysis(any(Analysis.class));
  }

  @Test
  void repeatedRequestIdWithDifferentDescriptionIsRejected() {
    service.createAnalysis(OWNER, request("req-1", "topic", 2));
    CreateAnalysisRequest changed = request("req-1", "topic", 2);
    changed.setDescription("another description");

    assertThrows(ConflictException.class, () -> service.createAnalysis(OWNER, changed));
    verify(store, times(1)).saveAnalysis(any(Analysis.class));
  }

  @Test
  void repeatedRequestIdWithDifferentMinimumEvidenceCountIsRejected() {
    service.createAnalysis(OWNER, request("req-1", "topic", 2));

    assertThrows(
        ConflictException.class, () -> service.createAnalysis(OWNER, request("req-1", "topic", 5)));
    verify(store, times(1)).saveAnalysis(any(Analysis.class));
  }

  @Test
  void omittedMinimumEvidenceCountMatchesExplicitDefault() {
    CreateAnalysisResponse first = service.createAnalysis(OWNER, request("req-1", "topic", null));
    CreateAnalysisResponse second = service.createAnalysis(OWNER, request("req-1", "topic", 1));

    assertEquals(first.getAnalysisId(), second.getAnalysisId());
    assertTrue(second.isReplayed());
  }

  @Test
  void differentRequestIdsCreateSeparateAnalyses() {
    CreateAnalysisResponse first = service.createAnalysis(OWNER, request("req-1", "topic", 1));
    CreateAnalysisResponse second = service.createAnalysis(OWNER, request("req-2", "topic", 1));

    assertEquals("ana-1", first.getAnalysisId());
    assertEquals("ana-2", second.getAnalysisId());
  }

  @Test
  void rejectsNullBody() {
    assertThrows(InvalidRequestException.class, () -> service.createAnalysis(OWNER, null));
  }

  @Test
  void rejectsMissingRequestId() {
    assertThrows(
        InvalidRequestException.class, () -> service.createAnalysis(
            OWNER, request(null, "topic", 1)));
    assertThrows(
        InvalidRequestException.class, () -> service.createAnalysis(
            OWNER, request(" ", "topic", 1)));
  }

  @Test
  void rejectsMissingTopic() {
    assertThrows(
        InvalidRequestException.class, () -> service.createAnalysis(
            OWNER, request("req-1", null, 1)));
    assertThrows(
        InvalidRequestException.class, () -> service.createAnalysis(
            OWNER, request("req-1", "", 1)));
  }

  // AI-generated (Claude Code): T2 and D1 from docs/partitions/api/create-analysis.md.
  @Test
  @DisplayName("T2 | A whitespace-only topic is rejected with 400")
  void rejectsWhitespaceOnlyTopic() {
    assertThrows(
        InvalidRequestException.class,
        () -> service.createAnalysis(OWNER, request("req-1", "   ", 1)));
    verify(store, never()).saveAnalysis(any(Analysis.class));
  }

  @Test
  @DisplayName("D1 | An omitted description is accepted and stored as null")
  void omittedDescriptionIsStoredAsNull() {
    CreateAnalysisRequest withoutDescription = request("req-1", "topic", 1);
    withoutDescription.setDescription(null);

    CreateAnalysisResponse response = service.createAnalysis(OWNER, withoutDescription);

    assertEquals(AnalysisStatus.OPEN, response.getStatus());
    ArgumentCaptor<Analysis> saved = ArgumentCaptor.forClass(Analysis.class);
    verify(store).saveAnalysis(saved.capture());
    assertNull(saved.getValue().getDescription());
  }

  // AI-generated (Claude Code): partitions for minimumEvidenceCount, fix for finding L1.
  // P1 below minimum (-1, 0): invalid. P2 at minimum (1): valid. P3 above minimum (2): valid.
  // P4 omitted (null): valid, default 1 (see defaultsMinimumEvidenceCountToOne).
  @Test
  void rejectsNegativeMinimumEvidenceCount() {
    assertThrows(
        InvalidRequestException.class, () -> service.createAnalysis(
            OWNER, request("req-1", "t", -1)));
    verify(store, never()).saveAnalysis(any(Analysis.class));
  }

  @Test
  void rejectsZeroMinimumEvidenceCount() {
    assertThrows(
        InvalidRequestException.class, () -> service.createAnalysis(
            OWNER, request("req-1", "t", 0)));
    verify(store, never()).saveAnalysis(any(Analysis.class));
  }

  @Test
  void acceptsMinimumEvidenceCountAtLowerBoundary() {
    CreateAnalysisResponse response = service.createAnalysis(OWNER, request("req-1", "topic", 1));

    assertEquals(1, response.getMinimumEvidenceCount());
  }

  @Test
  void acceptsMinimumEvidenceCountAboveLowerBoundary() {
    CreateAnalysisResponse response = service.createAnalysis(OWNER, request("req-1", "topic", 2));

    assertEquals(2, response.getMinimumEvidenceCount());
  }

  @Test
  void invalidRequestDoesNotConsumeRequestId() {
    assertThrows(
        InvalidRequestException.class, () -> service.createAnalysis(
            OWNER, request("req-1", null, 1)));

    CreateAnalysisResponse response = service.createAnalysis(OWNER, request("req-1", "topic", 1));

    assertFalse(response.isReplayed());
  }
}
