# Iteration-2 release reports (`v2.0-iter2`)

Evidence for the tagged second-iteration release. Regenerated from the green GitHub Actions
run on `main` at commit
[`61946c6`](https://github.com/Tanmay244/strata/commit/61946c6)
("Document live API testing and deployment operations (#108)"), which is the tip of `main`
when these files were prepared for issue #28.

## Style

- **Tool:** Checkstyle 10.17.0 via `maven-checkstyle-plugin` 3.4.0
- **Ruleset:** `google_checks.xml` (Google Java Style)
- **Result:** clean — `checkstyle-result.xml` has **0** `<error>` elements
- **Reproduce:** `mvn -B -ntp checkstyle:check`

## Coverage

- **Tool:** JaCoCo 0.8.12 (`jacoco:report` / `jacoco:check` in `pom.xml`)
- **Gate:** branch coverage ≥ **80%**
- **Measured branch coverage:** **91.35%** (243 covered, 23 missed of 266)
- **Raw data:** `jacoco.csv`, `jacoco.xml`
- **Reproduce:** `mvn -B -ntp clean verify`, then open `target/site/jacoco/index.html`

## CI

- **Workflow:** `.github/workflows/ci.yml` (style, SpotBugs+PMD, tests+coverage, Terraform, image)
- **Run:** [actions/runs/47973633675](https://github.com/Tanmay244/strata/actions/runs/47973633675)
- **Head:** `61946c6`
- **Maven tests:** 389 run, 0 failures, 0 errors, 0 skipped (includes Postgres Testcontainers)
- **Client CLI:** `node --test client/strata.test.mjs` — 0 skipped
- All five required checks: **success**

See also [`CI.md`](CI.md) for the per-job links.

## Tag

After this change is merged to `main`, create the annotated tag on that merge commit:

```bash
git checkout main && git pull
git tag -a v2.0-iter2 -m "Second iteration release"
git push origin v2.0-iter2
```

CI also runs on `v*` tags. Prefer tagging the merge commit that includes this `reports/release/`
tree so the tag and the committed reports describe the same tree.
