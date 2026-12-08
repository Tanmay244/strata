# Iteration 2 branch coverage on main

The [main revision `e008ba1`](https://github.com/Tanmay244/strata/commit/e008ba1b6a17840121b939ec712882a0e3320e59)
passed `mvn clean verify` on Java 17 with 200 tests, zero failures, and zero Checkstyle violations.
[GitHub CI](https://github.com/Tanmay244/strata/actions/runs/47732136520) also passed for this revision.

| JaCoCo branch coverage | Covered | Missed | Total | Target |
| ---: | ---: | ---: | ---: | ---: |
| 90.86% | 169 | 17 | 186 | 80% |

To reproduce the measurement, run `mvn clean verify` from the repository root and open
`target/site/jacoco/index.html`. The bundle-wide `BRANCH` counter in
`target/site/jacoco/jacoco.xml` gives the exact counts above.

The JaCoCo gate is raised to 80% in `pom.xml` under [#27](https://github.com/Tanmay244/strata/issues/27);
committed CSV/XML live in [`iteration-2/`](iteration-2/). Release-tag artifacts for `v2.0-iter2`
are in [`../release/`](../release/SUMMARY.md) (#28).
