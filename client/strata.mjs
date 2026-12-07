// AI-assisted implementation. See docs/ai-usage/owin-gong-client-cli.md.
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

async function post(url, path, body, token) {
  const headers = { 'Content-Type': 'application/json', Accept: 'application/json' };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  let response;
  try {
    response = await fetch(`${url}${path}`, {
      method: 'POST', headers, body: JSON.stringify(body), redirect: 'error',
      signal: AbortSignal.timeout(15_000),
    });
  } catch {
    throw new Error(`POST ${path} failed to connect or timed out. Check the service URL.`);
  }
  if (!response.ok) {
    const hint = response.status === 401 ? ' Check the bearer token or register again.' : '';
    throw new Error(`POST ${path} returned HTTP ${response.status}.${hint}`);
  }

  try {
    const result = await response.json();
    if (isObject(result)) {
      return result;
    }
  } catch (error) {
    if (!(error instanceof SyntaxError)) {
      throw new Error(`Could not read the response from POST ${path}.`);
    }
  }
  throw new Error(`POST ${path} did not return a JSON object.`);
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
    const { clientId, token } = await post(url, '/clients', { name });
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

async function submit(url, inputPath, profilePath, requestId) {
  if (!nonblank(requestId) || requestId.length > 100 || requestId !== requestId.trim()) {
    throw new Error('Use a request ID of 1–100 characters without surrounding whitespace.');
  }

  const input = await loadJson(inputPath);
  if (!isObject(input) || !nonblank(input.topic)
      || !Array.isArray(input.reviews) || input.reviews.length === 0) {
    throw new Error('The input must contain a topic and a nonempty reviews array.');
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
  const { analysisId } = await post(url, '/analyses', {
    requestId, topic: input.topic, minimumEvidenceCount: evidence.length,
  }, token);
  if (!nonblank(analysisId)) {
    throw new Error('The service did not return an analysis ID.');
  }
  console.log(`Analysis: ${analysisId}`);

  for (const review of evidence) {
    const receipt = await post(url, `/analyses/${encodeURIComponent(analysisId)}/evidence`,
      review, token);
    if (!nonblank(receipt.evidenceId) || !nonblank(receipt.acceptanceStatus)) {
      throw new Error(`The service did not return an evidence receipt for ${review.sourceId}.`);
    }
    console.log(`${review.sourceId}: ${receipt.acceptanceStatus} (${receipt.evidenceId})`);
  }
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
  if (!['register', 'submit'].includes(command) || positionals.length !== 2
      || (command === 'register' && values['request-id'] !== undefined)) {
    throw new Error(usage);
  }

  const url = baseUrl(values['base-url'] ?? STRATA_BASE_URL ?? defaultBaseUrl);
  const profile = values.profile ?? join(homedir(), '.strata-client.json');
  if (command === 'register') {
    await register(url, argument, profile);
  } else {
    await submit(url, argument, profile, values['request-id'] ?? randomUUID());
  }
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
