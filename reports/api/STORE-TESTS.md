# API tests across stores

On December 7, 2026, the same [ApiBoundaryTest](../../src/test/java/com/strata/api/ApiBoundaryTest.java)
passed against both stores at revision [`884f7ea`](https://github.com/Tanmay244/strata/commit/884f7ea61ff40978b93e055d336b1b5b9eb2444d),
which includes the Flyway migrations from [PR #90](https://github.com/Tanmay244/strata/pull/90).
Both runs used Java 17.0.21.1 and Maven 3.9.11.

| Store | Passed | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| In-memory (default) | 43 | 0 | 0 | 0 |
| PostgreSQL 16.14 (`postgres` profile) | 43 | 0 | 0 | 0 |

After #90 merged, both stores again passed all 43 boundary cases on `main` at
[`00cf4c7`](https://github.com/Tanmay244/strata/commit/00cf4c7fa65139665e0623b4f5bbe691436e0bbb),
with zero failures, errors, or skips in either run. The Postgres rerun also passed all seven cases
in `ClientScopingApiTest`. Flyway applied V1 to the fresh PostgreSQL 16.14 database before the
tests ran.

The suite starts Spring Boot on an ephemeral port and sends HTTP requests through the same
controllers, authentication filter, and services in both runs. It covers registration, bearer
authentication, and boundaries across all five analysis operations. Each test registers a client
and creates its fixtures through the API. The PostgreSQL run started with an empty local database.
Flyway applied migration V1 on startup, and a query after the run confirmed that PostgreSQL held
48 clients, 33 analyses, and 49 evidence records created during the suite.

## Reproduce the runs

With Java 17 and Maven, check out the tested revision or a revision that includes the migration.
From the repository root, run the suite using the default profile with no store override.

```bash
mvn clean test -Dtest=ApiBoundaryTest
```

Save `target/surefire-reports/TEST-com.strata.api.ApiBoundaryTest.xml` before the next `clean`.
Create an empty, disposable PostgreSQL 16 test database and export `STRATA_DB_PASSWORD` with its
password. Use your database URL and user in the second run.

```bash
SPRING_PROFILES_ACTIVE=postgres \
STRATA_DB_URL=jdbc:postgresql://127.0.0.1:5432/strata_test \
STRATA_DB_USER=strata \
mvn clean test -Dtest=ApiBoundaryTest
```

The startup log shows the active `postgres` profile, the database connection, and the applied
migration. Surefire writes the second result to the same XML path. The boundary suite exercises
each store during one service run. Durable idempotency and per-client ownership landed in
[#31](https://github.com/Tanmay244/strata/issues/31) and
[#35](https://github.com/Tanmay244/strata/issues/35).
