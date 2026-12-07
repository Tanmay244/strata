// AI-assisted: HTTP integration tests for client registration, evidence submission, and the panel.
// Usage record: docs/ai-usage/owin-gong-client-cli.md.
import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { once } from 'node:events';
import { mkdtemp, readFile, rm } from 'node:fs/promises';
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

test('registers and submits reviewer evidence with a reusable identity', async (t) => {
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

test('runs the review panel in order and stops when consensus fails', async (t) => {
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
  const run = () => exec(process.execPath, [cli, 'run', example, '--request-id', 'panel-1'], {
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
});
