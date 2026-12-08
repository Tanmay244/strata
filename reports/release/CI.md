# CI run for the iteration-2 release baseline

Source commit: [`61946c6`](https://github.com/Tanmay244/strata/commit/61946c6) on `main`.  
Full workflow run: https://github.com/Tanmay244/strata/actions/runs/47973633675

| Job | Result | Link |
| --- | --- | --- |
| Style (Checkstyle, Google Java Style) | success | https://github.com/Tanmay244/strata/actions/runs/47973633675/job/147165568540 |
| Static analysis (SpotBugs + find-sec-bugs, PMD) | success | https://github.com/Tanmay244/strata/actions/runs/47973633675/job/147165568456 |
| Unit, class, integration and API tests + coverage | success | https://github.com/Tanmay244/strata/actions/runs/47973633675/job/147165568138 |
| Infrastructure (Terraform format and validate) | success | https://github.com/Tanmay244/strata/actions/runs/47973633675/job/147165568482 |
| Container image build | success | https://github.com/Tanmay244/strata/actions/runs/47973633675/job/147165568586 |

Artifacts downloaded into this folder:

- Style job → `checkstyle-result.xml`
- Test job → `jacoco.csv`, `jacoco.xml` (from the `test-and-coverage-reports` artifact)
