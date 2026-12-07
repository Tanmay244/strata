// AI-assisted: HTTP integration tests for client registration, evidence submission, and the panel.
// Usage record: docs/ai-usage/owin-gong-client-cli.md.
import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { once } from 'node:events';
import { mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';

const exec = promisify(execFile);
const cli = fileURLToPath(new URL('./strata.mjs', import.meta.url));
const example = fileURLToPath(new URL('./examples/reviews.json', import.meta.url));

async function serve(t, handler) {
  const server = createServer(handler);
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => new Promise((resolve, reject) => {
    server.close((error) => error ? reject(error) : resolve());
  }));
  return `http://127.0.0.1:${server.address().port}`;
}

test('P1, P2, P3 | registers and submits reviewer evidence with a reusable identity', async (t) => {
  const directory = await mkdtemp(join(tmpdir(), 'strata-cli-test-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const profile = join(directory, 'profile.json');
  const requests = [];
  const url = await serve(t, async (request, response) => {
    const chunks = [];
    for await (const chunk of request) {
      chunks.push(chunk);
    }
    const body = JSON.parse(Buffer.concat(chunks).toString());
    requests.push({ method: request.method, path: request.url,
      auth: request.headers.authorization, body });

    response.setHeader('Content-Type', 'application/json');
    if (request.url === '/clients') {
      response.writeHead(201).end(JSON.stringify({ clientId: 'cli-1', token: 'test-token' }));
    } else if (request.url === '/analyses') {
      response.writeHead(201).end(JSON.stringify({ analysisId: 'ana-1' }));
    } else {
      response.end(JSON.stringify({ evidenceId: body.sourceId, acceptanceStatus: 'ACCEPTED' }));
    }
  });
  const env = { ...process.env, STRATA_BASE_URL: url, STRATA_TOKEN: '' };
  const run = (args, overrides = {}) => exec(process.execPath, [cli, ...args], {
    env: { ...env, ...overrides },
  });

  const registration = await run(['register', 'demo', '--base-url', url, '--profile', profile],
    { STRATA_BASE_URL: 'http://127.0.0.1:1' });
  assert.match(registration.stdout, /Registered cli-1/);
  assert.doesNotMatch(registration.stdout, /test-token/);
  assert.deepEqual(JSON.parse(await readFile(profile, 'utf8')), { baseUrl: url, token: 'test-token' });
  await assert.rejects(run(['register', 'again', '--profile', profile]), /Profile already exists/);

  const args = ['submit', example, '--profile', profile, '--request-id', 'demo-1'];
  const submission = await run(args);
  assert.match(submission.stdout, /Analysis: ana-1/);
  assert.equal(submission.stdout.match(/ACCEPTED/g).length, 2);
  await run(args, { STRATA_TOKEN: 'override-token' });

  assert.deepEqual(requests.map(({ method, path }) => [method, path]), [
    ['POST', '/clients'], ['POST', '/analyses'], ['POST', '/analyses/ana-1/evidence'],
    ['POST', '/analyses/ana-1/evidence'], ['POST', '/analyses'],
    ['POST', '/analyses/ana-1/evidence'], ['POST', '/analyses/ana-1/evidence'],
  ]);
  assert.equal(requests[0].auth, undefined);
  assert.deepEqual(requests[1].body, {
    requestId: 'demo-1', topic: 'Should we release the feature?', minimumEvidenceCount: 2,
  });
  assert.equal(requests[2].body.sourceId, 'reviewer-a');
  assert.equal(requests[3].body.sourceId, 'reviewer-b');
  assert.notEqual(requests[2].body.requestId, requests[3].body.requestId);
  assert.deepEqual(requests.slice(1, 4).map(({ body }) => body),
    requests.slice(4).map(({ body }) => body));
  assert.ok(requests.slice(1, 4).every(({ auth }) => auth === 'Bearer test-token'));
  assert.ok(requests.slice(4).every(({ auth }) => auth === 'Bearer override-token'));
});

test('P4, P5 | runs the review panel in order and stops when consensus fails', async (t) => {
  const requests = [];
  const responses = new Map([
    ['POST /analyses', { analysisId: 'ana-1' }],
    ['POST /analyses/ana-1/evidence', { evidenceId: 'ev-1', acceptanceStatus: 'ACCEPTED' }],
    ['GET /analyses/ana-1/conflicts', {
      conflictingSourcePairs: [['reviewer-a', 'reviewer-b']],
      conflictingClaims: [['APPROVE', 'REQUEST_CHANGES']],
      conflictSeverityScores: [0.8],
    }],
    ['POST /analyses/ana-1/consensus', {
      consensusResultId: 'con-1', consensusClaim: 'APPROVE', consensusConfidenceScore: 0.56,
    }],
    ['POST /analyses/ana-1/decision', { decisionId: 'dec-1', finalDecision: 'APPROVE',
      analysisStatus: 'FINALIZED' }],
  ]);
  let consensusStatus = 200;
  const url = await serve(t, async (request, response) => {
    const chunks = [];
    for await (const chunk of request) {
      chunks.push(chunk);
    }
    const route = `${request.method} ${request.url}`;
    requests.push({ route, auth: request.headers.authorization,
      body: chunks.length ? JSON.parse(Buffer.concat(chunks).toString()) : undefined });
    const status = route === 'POST /analyses/ana-1/consensus' ? consensusStatus : 200;
    const result = responses.get(route);
    response.writeHead(result ? status : 404, { 'Content-Type': 'application/json' })
      .end(JSON.stringify(result ?? {}));
  });
  const run = (input = example) => exec(process.execPath, [cli, 'run', input, '--request-id', 'panel-1'], {
    env: { ...process.env, STRATA_BASE_URL: url, STRATA_TOKEN: 'panel-token' },
  });

  const { stdout } = await run();
  const expectedOrder = [
    'POST /analyses', 'POST /analyses/ana-1/evidence', 'POST /analyses/ana-1/evidence',
    'GET /analyses/ana-1/conflicts', 'POST /analyses/ana-1/consensus',
    'POST /analyses/ana-1/decision',
  ];
  assert.deepEqual(requests.map(({ route }) => route), expectedOrder);
  assert.ok(requests.every(({ auth }) => auth === 'Bearer panel-token'));
  assert.deepEqual(requests.at(-1).body, { requestId: 'panel-1-decision', consensusResultId: 'con-1' });
  assert.match(stdout, /reviewer-a \(APPROVE\) vs reviewer-b \(REQUEST_CHANGES\), severity 0\.8/);
  assert.match(stdout, /Consensus: APPROVE \(con-1\)/);
  assert.match(stdout, /Decision: APPROVE \(dec-1\), FINALIZED/);

  consensusStatus = 409;
  await assert.rejects(run(), /POST \/analyses\/ana-1\/consensus returned HTTP 409/);
  assert.deepEqual(requests.slice(expectedOrder.length).map(({ route }) => route),
    expectedOrder.slice(0, -1));

  const directory = await mkdtemp(join(tmpdir(), 'strata-cli-panel-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const threeReviews = join(directory, 'three.json');
  const panel = JSON.parse(await readFile(example, 'utf8'));
  panel.reviews.push({ ...panel.reviews[0], sourceId: 'reviewer-c' });
  await writeFile(threeReviews, JSON.stringify(panel));
  consensusStatus = 200;
  const priorRequests = requests.length;
  await run(threeReviews);
  assert.deepEqual(requests.slice(priorRequests).map(({ route }) => route), [
    ...expectedOrder.slice(0, 3), 'POST /analyses/ana-1/evidence', ...expectedOrder.slice(3),
  ]);
});

const unreachableBaseUrl = 'http://127.0.0.1:1';

function runCli(args, overrides = {}) {
  return exec(process.execPath, [cli, ...args], {
    env: { ...process.env, STRATA_BASE_URL: unreachableBaseUrl, STRATA_TOKEN: 'test-token',
      ...overrides },
  });
}

test('P6, P16 | shows help and rejects invalid arguments and blank registration names', async () => {
  assert.match((await runCli(['--help'])).stdout, /Usage:/);
  for (const args of [['unknown', 'review.json'], ['submit'], ['submit', example, 'extra'],
    ['submit', example, '--unknown'], ['register', 'demo', '--request-id', 'id']]) {
    await assert.rejects(runCli(args), /Usage:|Unknown option/);
  }
  for (const name of ['', '   ']) {
    await assert.rejects(runCli(['register', name]), /A client name is required/);
  }
});

test('P7 | rejects malformed base URLs and unsupported URL components', async () => {
  await assert.rejects(runCli(['submit', example, '--base-url', 'not-a-url']), /Invalid URL/);
  for (const url of ['ftp://example.test', 'https://user:pass@example.test',
    'https://example.test?query=1', 'https://example.test#fragment']) {
    await assert.rejects(runCli(['submit', example, '--base-url', url]), /Use an HTTP or HTTPS base URL/);
  }
});

test('P8 | rejects missing, unreadable, or mismatched registration profiles', async (t) => {
  const directory = await mkdtemp(join(tmpdir(), 'strata-cli-profile-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const profile = join(directory, 'profile.json');
  const submit = () => runCli(['submit', example, '--profile', profile], { STRATA_TOKEN: '' });
  await assert.rejects(submit(), /Register first or set STRATA_TOKEN/);
  await writeFile(profile, '{');
  await assert.rejects(submit(), /Invalid JSON in/);
  for (const contents of [null, { baseUrl: unreachableBaseUrl, token: ' ' },
    { baseUrl: 'https://other.example', token: 'other-token' }]) {
    await writeFile(profile, JSON.stringify(contents));
    await assert.rejects(submit(), /Use a registration profile for this base URL/);
  }
});

test('P9 | reports an unauthorized response before submitting evidence', async (t) => {
  const requests = [];
  const url = await serve(t, (request, response) => {
    requests.push([request.method, request.url, request.headers.authorization]);
    response.writeHead(401).end();
  });
  await assert.rejects(runCli(['submit', example], { STRATA_BASE_URL: url,
    STRATA_TOKEN: 'unknown-token' }), /POST \/analyses returned HTTP 401. Check the bearer token/);
  assert.deepEqual(requests, [['POST', '/analyses', 'Bearer unknown-token']]);
});

test('P10, P11, P12 | rejects unusable review input before making HTTP requests', async (t) => {
  const directory = await mkdtemp(join(tmpdir(), 'strata-cli-input-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const fixturePath = join(directory, 'reviews.json');
  const submit = () => runCli(['submit', fixturePath]);
  await assert.rejects(submit(), /ENOENT/);
  await writeFile(fixturePath, '{');
  await assert.rejects(submit(), /Invalid JSON in/);

  const input = JSON.parse(await readFile(example, 'utf8'));
  for (const body of [null, { ...input, topic: undefined }, { ...input, topic: ' ' },
    { ...input, reviews: undefined }, { ...input, reviews: {} }, { ...input, reviews: [] }]) {
    await writeFile(fixturePath, JSON.stringify(body));
    await assert.rejects(submit(), /a topic and a nonempty reviews array/);
  }
  await writeFile(fixturePath, JSON.stringify({ ...input, reviews: input.reviews.slice(0, 1) }));
  await assert.rejects(runCli(['run', fixturePath]), /requires at least two reviews/);

  const [review] = input.reviews;
  const invalidReviews = [null, { ...review, confidenceScore: undefined },
    { ...review, confidenceScore: '0.5' }, { ...review, confidenceScore: -0.01 },
    { ...review, confidenceScore: 1.01 }, { ...review, metadata: [] }];
  for (const field of ['sourceId', 'claim', 'evidenceType']) {
    invalidReviews.push({ ...review, [field]: undefined }, { ...review, [field]: ' ' });
  }
  for (const item of invalidReviews) {
    await writeFile(fixturePath, JSON.stringify({ ...input, reviews: [item] }));
    await assert.rejects(submit(), /Review 1 needs a sourceId/);
  }
  const overflow = { ...input, reviews: [{ ...review, confidenceScore: 'overflow' }] };
  await writeFile(fixturePath, JSON.stringify(overflow).replace('"overflow"', '1e309'));
  await assert.rejects(submit(), /Review 1 needs a sourceId/);
});

test('P13 | rejects request IDs outside the CLI bounds', async () => {
  for (const id of ['', ' ', ' leading', 'trailing ', 'a'.repeat(101)]) {
    await assert.rejects(runCli(['submit', example, '--request-id', id]),
      /Use a request ID of 1–100 characters without surrounding whitespace/);
  }
});

test('P14, P15 | submits one review at confidence and request ID boundaries', async (t) => {
  const directory = await mkdtemp(join(tmpdir(), 'strata-cli-boundaries-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const fixturePath = join(directory, 'review.json');
  const bodies = [];
  const url = await serve(t, async (request, response) => {
    const chunks = [];
    for await (const chunk of request) {
      chunks.push(chunk);
    }
    bodies.push(JSON.parse(Buffer.concat(chunks).toString()));
    const result = request.url === '/analyses' ? { analysisId: 'ana-1' }
      : { evidenceId: 'ev-1', acceptanceStatus: 'ACCEPTED' };
    response.setHeader('Content-Type', 'application/json');
    response.end(JSON.stringify(result));
  });
  const input = JSON.parse(await readFile(example, 'utf8'));
  const [review] = input.reviews;

  for (const [requestId, confidenceScore, metadata] of [
    ['a', 0, undefined], ['a'.repeat(99), 0.01, null],
    ['a'.repeat(100), 1, { round: 2 }], [undefined, 0.99, undefined],
  ]) {
    const entry = { ...review, confidenceScore, metadata };
    await writeFile(fixturePath, JSON.stringify({ ...input, reviews: [entry] }));
    const args = ['submit', fixturePath];
    if (requestId !== undefined) {
      args.push('--request-id', requestId);
    }
    const { stdout } = await runCli(args, { STRATA_BASE_URL: url });
    const [analysis, evidence] = bodies.slice(-2);
    if (requestId === undefined) {
      assert.match(analysis.requestId, /^[0-9a-f-]{36}$/);
    } else {
      assert.equal(analysis.requestId, requestId);
    }
    assert.equal(analysis.minimumEvidenceCount, 1);
    assert.deepEqual(evidence, JSON.parse(JSON.stringify({ ...entry,
      requestId: `${analysis.requestId}-review-1` })));
    assert.match(stdout, /reviewer-a: ACCEPTED/);
  }
});
