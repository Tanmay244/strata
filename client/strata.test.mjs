// AI-assisted integration test. See docs/ai-usage/owin-gong-client-cli.md.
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

test('registers and submits reviewer evidence with a reusable identity', async (t) => {
  const directory = await mkdtemp(join(tmpdir(), 'strata-cli-test-'));
  t.after(() => rm(directory, { recursive: true, force: true }));
  const profile = join(directory, 'profile.json');
  const requests = [];
  const server = createServer(async (request, response) => {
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
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => new Promise((resolve, reject) => {
    server.close((error) => error ? reject(error) : resolve());
  }));
  const url = `http://127.0.0.1:${server.address().port}`;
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
