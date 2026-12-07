// AI-assisted: client registration, evidence submission, and review-panel workflow (#42, #43).
// Usage record: docs/ai-usage/owin-gong-client-cli.md.
import { randomUUID } from 'node:crypto';
import { open, readFile, unlink } from 'node:fs/promises';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { parseArgs } from 'node:util';

const { STRATA_BASE_URL, STRATA_TOKEN } = process.env;
const defaultBaseUrl = 'http://localhost:8080';
const usage = `Usage:
  node client/strata.mjs register <name> [--base-url URL] [--profile FILE]
  node client/strata.mjs submit <reviews.json> [--base-url URL] [--profile FILE]
                                              [--request-id ID]
  node client/strata.mjs run <reviews.json> [--base-url URL] [--profile FILE]
                                           [--request-id ID]

Environment: STRATA_BASE_URL overrides the local default (${defaultBaseUrl}).
STRATA_TOKEN supplies a bearer token in place of the registration profile.`;

function baseUrl(value) {
  const url = new URL(value);
  if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password
      || url.search || url.hash) {
    throw new Error('Use an HTTP or HTTPS base URL without credentials, a query, or a fragment.');
  }
  return url.href.replace(/\/+$/, '');
}

function nonblank(value) {
  return typeof value === 'string' && value.trim().length > 0;
}

function isObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

async function loadJson(path) {
  const input = await readFile(path, 'utf8');
  try {
    return JSON.parse(input.replace(/^\uFEFF/, ''));
  } catch {
    throw new Error(`Invalid JSON in ${path}.`);
  }
}

async function requestJson(method, url, path, token, body) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  let response;
  try {
    response = await fetch(`${url}${path}`, {
      method, headers, body: JSON.stringify(body), redirect: 'error',
      signal: AbortSignal.timeout(15_000),
    });
  } catch {
    throw new Error(`${method} ${path} failed to connect or timed out. Check the service URL.`);
  }
  if (!response.ok) {
    const hint = response.status === 401 ? ' Check the bearer token or register again.' : '';
    throw new Error(`${method} ${path} returned HTTP ${response.status}.${hint}`);
  }

  try {
    const result = await response.json();
    if (isObject(result)) {
      return result;
    }
  } catch (error) {
    if (!(error instanceof SyntaxError)) {
      throw new Error(`Could not read the response from ${method} ${path}.`);
    }
  }
  throw new Error(`${method} ${path} did not return a JSON object.`);
}

async function register(url, name, profilePath) {
  if (!nonblank(name)) {
    throw new Error('A client name is required.');
  }

  // Reserve the profile before registering so an existing token is never overwritten.
  const file = await open(profilePath, 'wx', 0o600).catch((error) => {
    if (error.code === 'EEXIST') {
      throw new Error(`Profile already exists at ${profilePath}. Choose a new --profile path.`);
    }
    throw error;
  });

  let saved = false;
  try {
    const { clientId, token } = await requestJson('POST', url, '/clients', undefined, { name });
    if (!nonblank(clientId) || !nonblank(token)) {
      throw new Error('The service did not return a client ID and bearer token.');
    }
    await file.writeFile(JSON.stringify({ baseUrl: url, token }) + '\n');
    saved = true;
    console.log(`Registered ${clientId}. Profile saved to ${profilePath}.`);
  } finally {
    await file.close();
    if (!saved) {
      await unlink(profilePath);
    }
  }
}

async function tokenFor(url, profilePath) {
  if (nonblank(STRATA_TOKEN)) {
    return STRATA_TOKEN.trim();
  }
  const profile = await loadJson(profilePath).catch((error) => {
    if (error.code === 'ENOENT') {
      throw new Error('Register first or set STRATA_TOKEN.');
    }
    throw error;
  });
  if (!isObject(profile) || !nonblank(profile.token) || profile.baseUrl !== url) {
    throw new Error('Use a registration profile for this base URL or set STRATA_TOKEN.');
  }
  return profile.token;
}

async function submitReviews(url, inputPath, profilePath, requestId, completePanel) {
  if (!nonblank(requestId) || requestId.length > 100 || requestId !== requestId.trim()) {
    throw new Error('Use a request ID of 1–100 characters without surrounding whitespace.');
  }

  const input = await loadJson(inputPath);
  if (!isObject(input) || !nonblank(input.topic)
      || !Array.isArray(input.reviews) || input.reviews.length === 0) {
    throw new Error('The input must contain a topic and a nonempty reviews array.');
  }
  if (completePanel && input.reviews.length < 2) {
    throw new Error('The review-panel run requires at least two reviews.');
  }
  const evidence = input.reviews.map((review, index) => {
    if (!isObject(review) || !nonblank(review.sourceId) || !nonblank(review.claim)
        || !nonblank(review.evidenceType) || !Number.isFinite(review.confidenceScore)
        || review.confidenceScore < 0 || review.confidenceScore > 1
        || (review.metadata != null && !isObject(review.metadata))) {
      throw new Error(`Review ${index + 1} needs a sourceId, claim, evidenceType, and confidenceScore in [0, 1]; metadata must be an object when supplied.`);
    }
    const { sourceId, claim, evidenceType, confidenceScore, metadata } = review;
    return { requestId: `${requestId}-review-${index + 1}`, sourceId, claim, evidenceType,
      confidenceScore, metadata };
  });

  const token = await tokenFor(url, profilePath);
  console.log(`Request ID: ${requestId}`);
  const { analysisId } = await requestJson('POST', url, '/analyses', token, {
    requestId, topic: input.topic, minimumEvidenceCount: evidence.length,
  });
  if (!nonblank(analysisId)) {
    throw new Error('The service did not return an analysis ID.');
  }
  console.log(`Analysis: ${analysisId}`);

  const analysisPath = `/analyses/${encodeURIComponent(analysisId)}`;
  for (const review of evidence) {
    const receipt = await requestJson('POST', url, `${analysisPath}/evidence`, token, review);
    if (!nonblank(receipt.evidenceId) || !nonblank(receipt.acceptanceStatus)) {
      throw new Error(`The service did not return an evidence receipt for ${review.sourceId}.`);
    }
    console.log(`${review.sourceId}: ${receipt.acceptanceStatus} (${receipt.evidenceId})`);
    if (completePanel && receipt.acceptanceStatus !== 'ACCEPTED') {
      throw new Error(`The review from ${review.sourceId} was not accepted.`);
    }
  }
  return { analysisPath, token };
}

async function completeReviewPanel(url, analysisPath, token, requestId) {
  const { conflictingSourcePairs, conflictingClaims, conflictSeverityScores } =
    await requestJson('GET', url, `${analysisPath}/conflicts`, token);
  if (!Array.isArray(conflictingSourcePairs) || !Array.isArray(conflictingClaims)
      || !Array.isArray(conflictSeverityScores)
      || conflictingSourcePairs.length !== conflictingClaims.length
      || conflictingSourcePairs.length !== conflictSeverityScores.length) {
    throw new Error('The service returned an invalid conflict report.');
  }

  console.log(`Conflicts: ${conflictingSourcePairs.length}`);
  for (const [index, sources] of conflictingSourcePairs.entries()) {
    const claims = conflictingClaims[index];
    const score = conflictSeverityScores[index];
    if (!Array.isArray(sources) || sources.length !== 2 || !sources.every(nonblank)
        || !Array.isArray(claims) || claims.length !== 2 || !claims.every(nonblank)
        || !Number.isFinite(score)) {
      throw new Error('The service returned an invalid conflict pair.');
    }
    console.log(`  ${sources[0]} (${claims[0]}) vs ${sources[1]} (${claims[1]}), severity ${score}`);
  }

  const { consensusResultId, consensusClaim, consensusConfidenceScore } =
    await requestJson('POST', url, `${analysisPath}/consensus`, token);
  if (!nonblank(consensusResultId) || !nonblank(consensusClaim)
      || !Number.isFinite(consensusConfidenceScore)) {
    throw new Error('The service returned an invalid consensus result.');
  }
  console.log(`Consensus: ${consensusClaim} (${consensusResultId}), confidence ${consensusConfidenceScore}`);

  const { decisionId, finalDecision, analysisStatus } = await requestJson(
    'POST', url, `${analysisPath}/decision`, token,
    { requestId: `${requestId}-decision`, consensusResultId },
  );
  if (!nonblank(decisionId) || !nonblank(finalDecision) || analysisStatus !== 'FINALIZED') {
    throw new Error('The service did not return a finalized decision.');
  }
  console.log(`Decision: ${finalDecision} (${decisionId}), ${analysisStatus}`);
}

async function main() {
  const { values, positionals } = parseArgs({
    allowPositionals: true,
    options: {
      'base-url': { type: 'string' },
      profile: { type: 'string' },
      'request-id': { type: 'string' },
      help: { type: 'boolean', short: 'h' },
    },
  });
  const [command, argument] = positionals;
  if (values.help || !command) {
    console.log(usage);
    return;
  }
  if (!['register', 'submit', 'run'].includes(command) || positionals.length !== 2
      || (command === 'register' && values['request-id'] !== undefined)) {
    throw new Error(usage);
  }

  const url = baseUrl(values['base-url'] ?? STRATA_BASE_URL ?? defaultBaseUrl);
  const profile = values.profile ?? join(homedir(), '.strata-client.json');
  if (command === 'register') {
    await register(url, argument, profile);
    return;
  }

  const requestId = values['request-id'] ?? randomUUID();
  const completePanel = command === 'run';
  const { analysisPath, token } = await submitReviews(url, argument, profile, requestId,
    completePanel);
  if (completePanel) {
    await completeReviewPanel(url, analysisPath, token, requestId);
  }
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
