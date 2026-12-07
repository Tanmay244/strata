package com.strata.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link Evidence#BY_ID}, the order every store's evidence is sorted into before
 * conflicts and consensus read it. Partitions: docs/partitions/units/Models.md.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
class EvidenceOrderingTest {

  @Test
  @DisplayName("M1 | Generated ids sort by number, not by text")
  void generatedIdsSortNumerically() {
    assertEquals(List.of("ev-2", "ev-10", "ev-100"), sorted("ev-100", "ev-10", "ev-2"));
  }

  @Test
  @DisplayName("M2 | Generated ids beyond the long range still sort by number")
  void hugeGeneratedIdsSortNumerically() {
    assertEquals(
        List.of("ev-9223372036854775807", "ev-9223372036854775808", "ev-99999999999999999999"),
        sorted("ev-99999999999999999999", "ev-9223372036854775808", "ev-9223372036854775807"));
  }

  @Test
  @DisplayName("M3 | Ids that are not generated sort after generated ones, by text")
  void otherIdsSortAfterGeneratedOnesByText() {
    assertEquals(List.of("ev-3", "custom-b", "ev-x"), sorted("ev-x", "custom-b", "ev-3"));
  }

  @Test
  @DisplayName("M4 | A missing id sorts last")
  void missingIdSortsLast() {
    assertEquals(Arrays.asList("ev-1", "z-other", null), sorted(null, "z-other", "ev-1"));
  }

  @Test
  @DisplayName("M5 | Equal ids compare equal")
  void equalIdsCompareEqual() {
    assertEquals(0, Evidence.BY_ID.compare(withId("ev-7"), withId("ev-7")));
  }

  private static List<String> sorted(String... ids) {
    List<Evidence> items = new ArrayList<>();
    for (String id : ids) {
      items.add(withId(id));
    }
    items.sort(Evidence.BY_ID);
    List<String> result = new ArrayList<>();
    items.forEach(item -> result.add(item.getEvidenceId()));
    return result;
  }

  private static Evidence withId(String id) {
    Evidence item = new Evidence();
    item.setEvidenceId(id);
    return item;
  }
}
