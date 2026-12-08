package com.strata.service;

import static com.strata.TestClients.OWNER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.strata.common.ConflictException;
import com.strata.dto.ComputeConsensusResponse;
import com.strata.dto.CreateAnalysisRequest;
import com.strata.dto.CreateAnalysisResponse;
import com.strata.dto.FinalizeDecisionRequest;
import com.strata.dto.FinalizeDecisionResponse;
import com.strata.dto.SubmitEvidenceRequest;
import com.strata.model.AnalysisStatus;
import com.strata.store.StrataStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Concurrency behavior the services must keep on every {@link StrataStore} (findings L5 and the
 * receipt part of L11). Each test starts its racing calls together behind a latch and checks
 * that only the outcomes a serial order allows can happen.
 *
 * <p>Partitions: docs/partitions/units/IdempotencyReceipts.md.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
abstract class AtomicTransitionsContract {

  private static final int RACERS = 8;
  private static final int ROUNDS = 20;

  private StrataStore store;
  private AnalysisService analyses;
  private EvidenceService evidence;
  private ConsensusService consensus;
  private DecisionService decisions;
  private ExecutorService pool;

  /** Returns a store with no records in it. */
  protected abstract StrataStore emptyStore();

  @BeforeEach
  void createServices() {
    store = emptyStore();
    analyses = new AnalysisService(store);
    evidence = new EvidenceService(store, new ObjectMapper());
    consensus = new ConsensusService(store);
    decisions = new DecisionService(store);
    pool = Executors.newFixedThreadPool(RACERS);
  }

  @AfterEach
  void stopPool() {
    pool.shutdownNow();
  }

  @Test
  @DisplayName("IR14 | Eight concurrent creates with one requestId make one analysis")
  void sameRequestIdSentConcurrentlyCreatesOneAnalysis() throws Exception {
    List<CreateAnalysisResponse> responses =
        race(RACERS, i -> () -> analyses.createAnalysis(OWNER, createRequest("req-same")));

    long created = responses.stream().filter(response -> !response.isReplayed()).count();
    assertEquals(1, created);
    responses.forEach(response ->
        assertEquals(responses.get(0).getAnalysisId(), response.getAnalysisId()));
  }

  @Test
  @DisplayName("A1 | Evidence racing consensus is either counted or rejected (L5)")
  void evidenceRacingConsensusIsEitherCountedOrRejected() throws Exception {
    for (int round = 0; round < ROUNDS; round++) {
      String analysisId = analysisWithEvidence("round-" + round, 1);
      SubmitEvidenceRequest lateRequest = evidenceRequest("late-" + round, "agent-z");
      CountDownLatch start = new CountDownLatch(1);
      Future<Object> late = pool.submit(() -> {
        start.await();
        return evidence.submitEvidence(OWNER, analysisId, lateRequest);
      });
      Future<ComputeConsensusResponse> result = pool.submit(() -> {
        start.await();
        return consensus.computeConsensus(OWNER, analysisId);
      });
      start.countDown();

      boolean lateAccepted = outcome(late) == null;
      int counted = result.get(10, TimeUnit.SECONDS).getEvidenceCount();
      // Serial orders allow: evidence first (accepted, counted) or consensus first (rejected).
      assertEquals(lateAccepted ? 2 : 1, counted, "round " + round);
    }
  }

  @Test
  @DisplayName("A2 | Concurrent finalizes with different requestIds finalize once (L5)")
  void concurrentFinalizesWithDifferentRequestIdsFinalizeOnce() throws Exception {
    String analysisId = analysisWithEvidence("finalize", 1);
    String consensusId = consensus.computeConsensus(OWNER, analysisId).getConsensusResultId();

    List<Throwable> failures = new ArrayList<>();
    List<Future<Object>> calls = new ArrayList<>();
    CountDownLatch start = new CountDownLatch(1);
    for (int i = 0; i < RACERS; i++) {
      FinalizeDecisionRequest request = finalizeRequest("dec-" + i, consensusId);
      calls.add(pool.submit(() -> {
        start.await();
        return decisions.finalizeDecision(OWNER, analysisId, request);
      }));
    }
    start.countDown();
    for (Future<Object> call : calls) {
      Throwable failure = outcome(call);
      if (failure != null) {
        failures.add(failure);
      }
    }

    assertEquals(RACERS - 1, failures.size());
    failures.forEach(failure -> assertInstanceOf(ConflictException.class, failure));
    assertTrue(store.findDecisionByAnalysis(analysisId).isPresent());
  }

  // AI-generated (Claude Code): I5 from docs/partitions/api/finalize-decision.md.
  @Test
  @DisplayName("I5, A3 | Eight identical concurrent finalizes give one decision and no error")
  void identicalConcurrentFinalizesGiveOneDecision() throws Exception {
    String analysisId = analysisWithEvidence("identical", 1);
    String consensusId = consensus.computeConsensus(OWNER, analysisId).getConsensusResultId();

    List<FinalizeDecisionResponse> responses = race(RACERS,
        i -> () -> decisions.finalizeDecision(
            OWNER, analysisId, finalizeRequest("dec-same", consensusId)));

    String decisionId = store.findDecisionByAnalysis(analysisId).orElseThrow().getDecisionId();
    responses.forEach(response -> assertEquals(decisionId, response.getDecisionId()));
    assertEquals(
        AnalysisStatus.FINALIZED, store.findAnalysis(analysisId).orElseThrow().getStatus());
  }

  @Test
  @DisplayName("IR15 | A receipt answers a replay sent to a new service instance")
  void receiptsOutliveTheServiceThatWroteThem() {
    CreateAnalysisResponse first = analyses.createAnalysis(OWNER, createRequest("req-restart"));

    // A new service instance on the same store stands in for a restarted application.
    CreateAnalysisResponse replay =
        new AnalysisService(store).createAnalysis(OWNER, createRequest("req-restart"));

    assertTrue(replay.isReplayed());
    assertEquals(first.getAnalysisId(), replay.getAnalysisId());
  }

  /** Creates an analysis with one accepted piece of evidence and returns its id. */
  private String analysisWithEvidence(String key, int minimumEvidenceCount) {
    CreateAnalysisRequest create = createRequest("ana-" + key);
    create.setMinimumEvidenceCount(minimumEvidenceCount);
    String analysisId = analyses.createAnalysis(OWNER, create).getAnalysisId();
    evidence.submitEvidence(OWNER, analysisId, evidenceRequest("ev-" + key, "agent-a"));
    return analysisId;
  }

  /** Runs {@code count} calls at once and returns their results in submission order. */
  private <T> List<T> race(int count, IntFunction<Callable<T>> calls)
      throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<Future<T>> futures = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      Callable<T> call = calls.apply(i);
      futures.add(pool.submit(() -> {
        start.await();
        return call.call();
      }));
    }
    start.countDown();
    List<T> results = new ArrayList<>();
    for (Future<T> future : futures) {
      results.add(future.get(10, TimeUnit.SECONDS));
    }
    return results;
  }

  /** Returns null when the call succeeded, or what it threw. A 409 is the only allowed refusal. */
  private static Throwable outcome(Future<?> call) throws Exception {
    try {
      call.get(10, TimeUnit.SECONDS);
      return null;
    } catch (ExecutionException ex) {
      Throwable cause = ex.getCause();
      if (cause instanceof ResponseStatusException status) {
        assertEquals(HttpStatus.CONFLICT, status.getStatusCode());
      }
      return cause;
    }
  }

  private static CreateAnalysisRequest createRequest(String requestId) {
    CreateAnalysisRequest request = new CreateAnalysisRequest();
    request.setRequestId(requestId);
    request.setTopic("Deploy v2.0?");
    return request;
  }

  private static SubmitEvidenceRequest evidenceRequest(String requestId, String sourceId) {
    SubmitEvidenceRequest request = new SubmitEvidenceRequest();
    request.setRequestId(requestId);
    request.setSourceId(sourceId);
    request.setClaim("APPROVE");
    request.setConfidenceScore(0.8);
    request.setEvidenceType("review");
    return request;
  }

  private static FinalizeDecisionRequest finalizeRequest(String requestId, String consensusId) {
    FinalizeDecisionRequest request = new FinalizeDecisionRequest();
    request.setRequestId(requestId);
    request.setConsensusResultId(consensusId);
    return request;
  }
}
