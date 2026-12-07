# Strata reviewer CLI

The CLI reads reviewer evidence from a JSON file and runs a review panel over the Strata HTTP API.
It requires Node.js 22 or newer. Run it directly from the repository root with no dependency
installation or build step.

## Run locally

Start the service with `mvn spring-boot:run` in one terminal, then run these commands in another:

```sh
node client/strata.mjs register my-laptop
node client/strata.mjs run client/examples/reviews.json
```

`run` requires at least two reviews. It creates an analysis, submits each review, detects
conflicts using the service's default threshold, computes consensus, and finalizes the decision.
For the example, expect two `ACCEPTED` receipts, a conflict between `reviewer-a` and `reviewer-b`
with severity `0.8`, an `APPROVE` consensus, and a `FINALIZED` decision. IDs and consensus
confidence depend on the service. Use `submit` to create an analysis and submit evidence only.

Each new invocation gets a fresh request ID. To retry an interrupted command, rerun the same file
and command with `--request-id` and the ID printed by the first attempt. Keep the review order and
contents the same so the service can match earlier requests. A deployment that rejects consensus
after finalization may return `409` when rerunning a panel it already finalized.

## Connect to another service instance

Use `--base-url` or set `STRATA_BASE_URL`. The default is `http://localhost:8080`. For a cloud
deployment, use its HTTPS URL. Register once per CLI instance, with a separate profile for each
instance or service URL:

```sh
node client/strata.mjs register my-laptop --base-url https://strata.example --profile ../strata-demo-profile.json
node client/strata.mjs run client/examples/reviews.json --base-url https://strata.example --profile ../strata-demo-profile.json
```

Replace `https://strata.example` with your deployment URL. Keep the profile outside the repository.
By default, registration saves the bearer token to `.strata-client.json` in your
home directory. Each registration creates a distinct service identity. If you have a token already,
set `STRATA_TOKEN` in your environment to use it instead of reading a profile. If a local service
restart clears its in-memory registrations, register again with a fresh profile path.

## Test the CLI

Run `node --test client/strata.test.mjs` from the repository root. The tests use a local HTTP
server to check registration, bearer tokens, submitted evidence, request IDs on retry, and the
review-panel call order. They also verify that a failed consensus call stops the run before
finalization.
