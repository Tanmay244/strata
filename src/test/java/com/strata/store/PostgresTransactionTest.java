package com.strata.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.PostgresTestDatabase;
import com.strata.common.Timestamps;
import com.strata.model.AcceptanceStatus;
import com.strata.model.Analysis;
import com.strata.model.AnalysisStatus;
import com.strata.model.Evidence;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * What only a real database can show: transactions roll back, the analysis row lock makes a
 * second unit of work wait, and the schema rejects data the services would never write.
 * Integrates with: Postgres 16 transactions, row locks and the V1 constraints.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
@EnabledIf("com.strata.PostgresTestDatabase#isAvailable")
class PostgresTransactionTest {

  private JdbcStrataStore store;
  private ExecutorService pool;

  @BeforeEach
  void setUp() {
    store = PostgresTestDatabase.emptyStore();
    pool = Executors.newFixedThreadPool(2);
  }

  @AfterEach
  void tearDown() {
    pool.shutdownNow();
  }

  @Test
  void failedUnitOfWorkLeavesNothingBehind() {
    assertThrows(IllegalStateException.class, () -> store.inTransaction(() -> {
      store.saveReceipt("cli-1", "create-analysis", "req-1", "ana-1");
      store.saveAnalysis(analysis("ana-1"));
      throw new IllegalStateException("simulated failure after both writes");
    }));

    assertTrue(store.findAnalysis("ana-1").isEmpty());
    assertTrue(store.findReceipt("cli-1", "create-analysis", "req-1").isEmpty());
  }

  @Test
  void secondUnitOfWorkOnTheSameAnalysisWaitsForTheFirst() throws Exception {
    store.saveAnalysis(analysis("ana-1"));
    CountDownLatch firstHoldsLock = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);

    final Future<?> first = pool.submit(() -> store.inAnalysisTransaction("ana-1", () -> {
      firstHoldsLock.countDown();
      await(releaseFirst);
      Analysis analysis = store.findAnalysis("ana-1").orElseThrow();
      analysis.setStatus(AnalysisStatus.READY);
      return store.saveAnalysis(analysis);
    }));
    assertTrue(firstHoldsLock.await(10, TimeUnit.SECONDS));
    Future<AnalysisStatus> second = pool.submit(() -> store.inAnalysisTransaction("ana-1",
        () -> store.findAnalysis("ana-1").orElseThrow().getStatus()));

    // The second unit cannot read the analysis while the first holds the row lock.
    Thread.sleep(300);
    assertFalse(second.isDone());
    releaseFirst.countDown();
    first.get(10, TimeUnit.SECONDS);

    // Once it gets the lock it sees the first unit's committed change.
    assertEquals(AnalysisStatus.READY, second.get(10, TimeUnit.SECONDS));
  }

  @Test
  void unitsOfWorkOnDifferentAnalysesDoNotWait() throws Exception {
    store.saveAnalysis(analysis("ana-1"));
    store.saveAnalysis(analysis("ana-2"));
    CountDownLatch firstHoldsLock = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);

    final Future<?> first = pool.submit(() -> store.inAnalysisTransaction("ana-1", () -> {
      firstHoldsLock.countDown();
      return await(releaseFirst);
    }));
    assertTrue(firstHoldsLock.await(10, TimeUnit.SECONDS));

    String other = pool.submit(() -> store.inAnalysisTransaction("ana-2",
        () -> store.findAnalysis("ana-2").orElseThrow().getAnalysisId()))
        .get(10, TimeUnit.SECONDS);

    assertEquals("ana-2", other);
    releaseFirst.countDown();
    first.get(10, TimeUnit.SECONDS);
  }

  @Test
  void schemaRejectsConfidenceOutsideZeroToOne() {
    store.saveAnalysis(analysis("ana-1"));
    Evidence item = evidence("ev-1", "ana-1");
    item.setConfidenceScore(1.5);

    assertThrows(DataIntegrityViolationException.class, () -> store.saveEvidence(item));
  }

  @Test
  void schemaRejectsEvidenceForAnUnknownAnalysis() {
    assertThrows(DataIntegrityViolationException.class,
        () -> store.saveEvidence(evidence("ev-1", "ana-404")));
  }

  @Test
  void schemaRejectsMinimumEvidenceCountBelowOne() {
    Analysis analysis = analysis("ana-1");
    analysis.setMinimumEvidenceCount(0);

    assertThrows(DataIntegrityViolationException.class, () -> store.saveAnalysis(analysis));
  }

  private static boolean await(CountDownLatch latch) {
    try {
      return latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(ex);
    }
  }

  private static Analysis analysis(String id) {
    Analysis analysis = new Analysis();
    analysis.setAnalysisId(id);
    analysis.setRequestId("req-" + id);
    analysis.setTopic("Deploy v2.0?");
    analysis.setMinimumEvidenceCount(1);
    analysis.setStatus(AnalysisStatus.OPEN);
    analysis.setCreatedAt(Timestamps.now());
    return analysis;
  }

  private static Evidence evidence(String id, String analysisId) {
    Evidence item = new Evidence();
    item.setEvidenceId(id);
    item.setAnalysisId(analysisId);
    item.setRequestId("req-" + id);
    item.setSourceId("agent-a");
    item.setClaim("APPROVE");
    item.setEvidenceType("review");
    item.setConfidenceScore(0.9);
    item.setNormalizedConfidenceScore(0.9);
    item.setMetadata(Map.of());
    item.setSubmittedAt(Timestamps.now());
    item.setAcceptanceStatus(AcceptanceStatus.ACCEPTED);
    return item;
  }
}
