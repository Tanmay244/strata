package com.strata.dto;

import java.util.List;

/**
 * Read-only conflict report. The same index in each list describes one evidence pair.
 * For example, conflictingSourcePairs[0], conflictSeverityScores[0], and conflictingClaims[0]
 * describe the first conflict, with the two claims in the same order as their sources.
 *
 * @param conflictingSourcePairs source identifiers, two per pair
 * @param conflictSeverityScores severity in [0, 1] for each pair
 * @param conflictingClaims original claims, in source-pair order
 */
public record DetectConflictsResponse(
    List<List<String>> conflictingSourcePairs,
    List<Double> conflictSeverityScores,
    List<List<String>> conflictingClaims) {

  /** Copies both list levels so callers cannot accidentally change a returned report. */
  public DetectConflictsResponse {
    conflictingSourcePairs = copyPairs(conflictingSourcePairs);
    conflictSeverityScores = List.copyOf(conflictSeverityScores);
    conflictingClaims = copyPairs(conflictingClaims);
  }

  /** Returns an unmodifiable copy so callers cannot mutate the stored report. */
  @Override
  public List<List<String>> conflictingSourcePairs() {
    return copyPairs(conflictingSourcePairs);
  }

  /** Returns an unmodifiable copy so callers cannot mutate the stored report. */
  @Override
  public List<Double> conflictSeverityScores() {
    return List.copyOf(conflictSeverityScores);
  }

  /** Returns an unmodifiable copy so callers cannot mutate the stored report. */
  @Override
  public List<List<String>> conflictingClaims() {
    return copyPairs(conflictingClaims);
  }

  private static List<List<String>> copyPairs(List<List<String>> pairs) {
    return pairs.stream().map(List::copyOf).toList();
  }
}
