# Reports

Committed evidence for the grader. Each report states the tool, rule set and what was analyzed.

| Folder | Contents |
| --- | --- |
| `static-analysis/before/` | SpotBugs, PMD and AI-review output on `v1.0-iter1` code, before any fixes |
| `static-analysis/after/` | Same tools after fixes, no findings; includes clean AI review |
| `style/baseline/` | Checkstyle report for the iteration-1 code |
| [`api/STORE-TESTS.md`](api/STORE-TESTS.md) | HTTP boundary test results for the in-memory and PostgreSQL stores |
| `coverage/baseline/` | JaCoCo report for the iteration-1 code |
| [`coverage/iteration-2-main.md`](coverage/iteration-2-main.md) | Measured branch coverage on iteration-2 `main` (W6) |
| `coverage/iteration-2/` | JaCoCo CSV/XML and summary after raising the 80% gate (W1) |
| [`release/`](release/SUMMARY.md) | CI, Checkstyle and JaCoCo for the iteration-2 release tag `v2.0-iter2` (W1 #28) |
