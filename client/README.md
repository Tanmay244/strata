# Strata reviewer CLI

The standalone CLI reads reviewer evidence from a JSON file and runs a review panel over the
Strata HTTP API.

## Build requirements

Install Node.js 22 or newer. The CLI uses Node's standard library and runs directly from the
repository root. It has no separate build or dependency installation. To run the service locally,
follow the [Java 17 and Maven setup](../README.md#build-run-test).

## Run locally

Start the service with `mvn spring-boot:run` in one terminal, then run these commands in another:

```sh
node client/strata.mjs register my-laptop
node client/strata.mjs run client/examples/reviews.json
```

`run` requires at least two reviews. It creates an analysis, submits each review, detects
conflicts using the service's default threshold, computes consensus, and finalizes the decision.
Use `submit` to create an analysis and submit evidence only. The
[end-to-end checklist](E2E.md) lists the exact sample inputs and expected output for `run`.

Each new invocation gets a fresh request ID. To retry an interrupted command, rerun the same file
and command with `--request-id` and the ID printed by the first attempt. Keep the review order and
contents the same so the service can match earlier requests. A deployment that rejects consensus
after finalization may return `409` when rerunning a panel it already finalized.

## Connect to the cloud service

Use `--base-url` or set `STRATA_BASE_URL`. The default is `http://localhost:8080`. For a cloud
deployment, use its HTTPS URL. Register once per CLI instance, with a separate profile for each
instance or service URL:

```sh
node client/strata.mjs register my-laptop --base-url https://strata.example --profile ../strata-demo-profile.json
node client/strata.mjs run client/examples/reviews.json --base-url https://strata.example --profile ../strata-demo-profile.json
```

Replace `https://strata.example` in both commands with the deployed service's HTTPS base URL.
Keep the profile outside the repository. By default, registration saves the bearer token to
`.strata-client.json` in your home directory. Each instance registers separately and sends its
own bearer token, which the service uses to identify the caller. If you already have a token,
set `STRATA_TOKEN` in your environment to use it instead of reading a profile. If a local service
restart clears its in-memory registrations, register again with a fresh profile path.

## Test the CLI

Run `node --test client/strata.test.mjs` from the repository root. The tests use a local HTTP
server to check registration, bearer tokens, submitted evidence, request IDs on retry, and the
review-panel call order. They also verify that a failed consensus call stops the run before
finalization.
