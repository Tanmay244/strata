# Strata reviewer CLI

The CLI reads reviewer evidence from a JSON file, creates an analysis, and submits each
review over the Strata HTTP API. It requires Node.js 22 or newer. Run it directly from the
repository root with no dependency installation or build step.

## Run locally

Start the service with `mvn spring-boot:run` in one terminal, then run these commands in another:

```sh
node client/strata.mjs register my-laptop
node client/strata.mjs submit client/examples/reviews.json
```

The command prints the request ID, analysis ID, and one evidence receipt per reviewer. For the
example, expect two `ACCEPTED` receipts.

Each new submission gets a fresh request ID. To retry a failed submission, rerun the same file
with `--request-id` and the ID printed by the first attempt. Keep the review order and contents
the same so the service can match earlier requests.

## Connect to another service instance

Use `--base-url` or set `STRATA_BASE_URL`. The default is `http://localhost:8080`. For a cloud
deployment, use its HTTPS URL. Register once per CLI instance, with a separate profile for each
instance or service URL:

```sh
node client/strata.mjs register my-laptop --base-url https://strata.example --profile ../strata-demo-profile.json
node client/strata.mjs submit client/examples/reviews.json --base-url https://strata.example --profile ../strata-demo-profile.json
```

Replace `https://strata.example` with your deployment URL. Keep the profile outside the repository.
By default, registration saves the bearer token to `.strata-client.json` in your
home directory. Each registration creates a distinct service identity. If you have a token already,
set `STRATA_TOKEN` in your environment to use it instead of reading a profile. If a local service
restart clears its in-memory registrations, register again with a fresh profile path.

## Test the CLI

Run `node --test client/strata.test.mjs` from the repository root. The test uses a local HTTP
server and checks registration, bearer tokens, submitted evidence, and request IDs on retry.
