const assert = require('node:assert/strict');
const { spawn, spawnSync } = require('node:child_process');
const { createHash } = require('node:crypto');
const { createServer } = require('node:http');
const { chmodSync, copyFileSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, symlinkSync, writeFileSync } = require('node:fs');
const { tmpdir } = require('node:os');
const { join, resolve } = require('node:path');
const test = require('node:test');

const repositoryRoot = resolve(__dirname, '../..');
const registryDistTagsUrl = 'https://registry.npmjs.org/-/package/seed4j-cli/dist-tags';

test('a newer experimental npm release is reported after a successful command', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });

  const result = fixture.run(['--version']);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
  assert.match(result.stderr, /1\.2\.0-experimental\.3/);
  assert.match(result.stderr, /1\.2\.0-experimental\.12/);
  assert.match(result.stderr, /npm install -g seed4j-cli@experimental/);
  assert.deepEqual(fixture.registryRequests(), [registryDistTagsUrl]);
});

test('a release notice cannot fail a successful command when stderr rejects the write', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });

  const result = fixture.run(['--version'], { STDERR_WRITE_ERROR: 'EBADF' });

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
});

test('a skill notice cannot fail a successful command when stderr is broken', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');

  const result = fixture.run(['--version'], { STDERR_WRITE_ERROR: 'EPIPE' });

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
});

test('a linked local skill is reported without following the link', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const external = join(fixture.root, 'external-skill');
  mkdirSync(external);
  writeFileSync(join(external, 'SKILL.md'), 'External skill\n');
  const skillParent = join(fixture.project, '.agents/skills');
  mkdirSync(skillParent, { recursive: true });
  symlinkSync(external, join(skillParent, 'seed4j-cli'));

  const result = fixture.run(['--version']);

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /differs from the bundled skill/);
  assert.match(result.stderr, /seed4j skill install/);
  assert.equal(readFileSync(join(external, 'SKILL.md'), 'utf8'), 'External skill\n');
});

test('an identical installed skill does not produce a notice', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill({ 'SKILL.md': 'Bundled skill\n', 'references/usage.md': 'Usage\n' });
  const skill = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(join(skill, 'references'), { recursive: true });
  writeFileSync(join(skill, 'SKILL.md'), 'Bundled skill\n');
  writeFileSync(join(skill, 'references/usage.md'), 'Usage\n');

  const result = fixture.run(['--version']);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
});

test('an experimental release is reported once per rolling day and a new release is reported independently', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });

  const first = fixture.run(['--version'], { TEST_NOW: '1000000000' });
  const repeated = fixture.run(['--version'], { TEST_NOW: '1000001000' });
  fixture.registry({ experimental: '1.2.0-experimental.13' });
  const refreshed = fixture.run(['--version'], { TEST_NOW: '1086401000' });

  assert.match(first.stderr, /experimental\.12/);
  assert.equal(repeated.stderr, '');
  assert.match(refreshed.stderr, /experimental\.13/);
  assert.equal(fixture.registryCalls(), 2);
});

test('malformed cache containers still persist a single notice across invocations', t => {
  for (const cache of [[], { notices: 'invalid' }, { notices: [] }]) {
    const fixture = createFixture(t);
    fixture.registry({ experimental: '1.2.0-experimental.12' });
    fixture.cache(cache);

    const first = fixture.run(['--version']);
    const repeated = fixture.run(['--version']);

    assert.equal(first.status, 0, first.stderr);
    assert.match(first.stderr, /experimental\.12/);
    assert.equal(repeated.status, 0, repeated.stderr);
    assert.equal(repeated.stderr, '', JSON.stringify(cache));
  }
});

test('a corrupt cache is replaced after a successful background lookup', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });
  const cacheDirectory = join(fixture.home, '.cache/seed4j-cli');
  mkdirSync(cacheDirectory, { recursive: true });
  writeFileSync(join(cacheDirectory, 'update-notifications.json'), '{broken');

  const result = fixture.run(['--version']);
  await waitFor(() => fixture.cachedRegistry()?.version === '1.2.0-experimental.12');

  assert.equal(result.status, 0, result.stderr);
  assert.equal(fixture.registryCalls(), 1);
  assert.equal(fixture.cachedRegistry().consecutiveFailures, 0);
});

test('a cache write failure stays silent and leaves no temporary file', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });
  const cacheDirectory = join(fixture.home, '.cache/seed4j-cli');
  mkdirSync(join(cacheDirectory, 'update-notifications.json'), { recursive: true });

  const result = fixture.run(['--version']);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
  assert.equal(result.stderr, '');
  assert.deepEqual(readdirSync(cacheDirectory), ['update-notifications.json']);
});

test('a worker launch failure records its category without changing command output', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });

  const result = fixture.run(['--version'], { WORKER_SPAWN_ERROR: '1', TEST_NOW: '1000000000' });

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
  assert.equal(result.stderr, '');
  assert.equal(fixture.cachedRegistry().failureCategory, 'launch');
  assert.equal(fixture.cachedRegistry().consecutiveFailures, 1);
  assert.equal(fixture.cachedRegistry().nextAttemptAt, 1000060000);
});

test('equal, older, missing, and malformed experimental tags do not produce a notice', t => {
  for (const tags of [
    { experimental: '1.2.0-experimental.3' },
    { experimental: '1.2.0-experimental.2' },
    { experimental: '1.1.9-experimental.99' },
    {},
    { experimental: 'latest' },
  ]) {
    const fixture = createFixture(t);
    fixture.registry(tags);

    const result = fixture.run(['--version']);

    assert.equal(result.status, 0, result.stderr);
    assert.equal(result.stderr, '', JSON.stringify(tags));
  }
});

test('HTTP and invalid registry responses record distinct failures without losing the last success', async t => {
  for (const [response, category] of [
    [{ status: 500 }, 'http'],
    [{ experimental: 'latest' }, 'invalid-response'],
    [{ malformedBody: true }, 'invalid-response'],
  ]) {
    const fixture = createFixture(t);
    fixture.cache({ registry: { version: '1.2.0-experimental.12', checkedAt: 1000000000 } });
    fixture.registry(response);

    const result = fixture.run(['--version'], { TEST_NOW: '1021600000' });
    await waitFor(() => fixture.cachedRegistry()?.failureCategory === category);

    assert.equal(result.status, 0, result.stderr);
    assert.equal(result.stderr, '');
    assert.equal(fixture.cachedRegistry().version, '1.2.0-experimental.12');
    assert.equal(fixture.cachedRegistry().checkedAt, 1000000000);
    assert.equal(fixture.cachedRegistry().failedAt, 1021600000);
  }
});

test('registry failures wait 1, 5, 15, then 60 minutes and success clears the sequence', async t => {
  const fixture = createFixture(t);
  fixture.registry({ error: 'offline' });

  const first = fixture.run(['--version'], { TEST_NOW: '1000000000' });
  await waitFor(() => fixture.cachedRegistry()?.consecutiveFailures === 1);
  const backoff = fixture.run(['--version'], { TEST_NOW: '1000059999' });
  const second = fixture.run(['--version'], { TEST_NOW: '1000060000' });
  await waitFor(() => fixture.cachedRegistry()?.consecutiveFailures === 2);
  const third = fixture.run(['--version'], { TEST_NOW: '1000360000' });
  await waitFor(() => fixture.cachedRegistry()?.consecutiveFailures === 3);
  const fourth = fixture.run(['--version'], { TEST_NOW: '1001260000' });
  await waitFor(() => fixture.cachedRegistry()?.consecutiveFailures === 4);
  const fifth = fixture.run(['--version'], { TEST_NOW: '1004860000' });
  await waitFor(() => fixture.cachedRegistry()?.consecutiveFailures === 5);
  const afterFifth = fixture.cachedRegistry();
  fixture.registry({ experimental: '1.2.0-experimental.12' });
  const recovered = fixture.run(['--version'], { TEST_NOW: '1008460000' });
  await waitFor(() => fixture.cachedRegistry()?.version === '1.2.0-experimental.12');

  assert.equal(first.stdout, 'Java result\n');
  assert.equal(first.stderr, '');
  assert.equal(backoff.stderr, '');
  assert.equal(second.stderr, '');
  assert.equal(third.stderr, '');
  assert.equal(fourth.stderr, '');
  assert.equal(fifth.stderr, '');
  assert.equal(recovered.status, 0);
  assert.equal(fixture.registryCalls(), 6);
  assert.equal(afterFifth.attemptedAt, 1004860000);
  assert.equal(afterFifth.failedAt, 1004860000);
  assert.equal(afterFifth.nextAttemptAt, 1008460000);
  assert.equal(fixture.cachedRegistry().consecutiveFailures, 0);
  assert.equal(fixture.cachedRegistry().failureCategory, undefined);
});

test('a slow registry lookup is saved after a quick command and reported on the next run', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12', delayMs: 1200 });

  const started = Date.now();
  const result = fixture.run(['--version']);
  const elapsed = Date.now() - started;

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
  assert.equal(result.stderr, '');
  assert.ok(elapsed < 1000, `Command took ${elapsed} ms`);
  await waitFor(() => fixture.cachedRegistry()?.version === '1.2.0-experimental.12');

  const next = fixture.run(['--version']);

  assert.match(next.stderr, /experimental\.12/);
  assert.equal(fixture.registryCalls(), 1);
});

test('the registry lookup expires after five seconds including response reading', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12', bodyDelayMs: 6000 });

  const result = fixture.run(['--version'], { FAKE_JAVA_DELAY_MS: '1300' });
  await waitFor(() => fixture.cachedRegistry()?.failureCategory === 'timeout', 7000);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
  assert.equal(fixture.registryCalls(), 1);
  assert.equal(fixture.cachedRegistry().consecutiveFailures, 1);
});

test('a header request aborted at the deadline is recorded as a timeout', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12', delayMs: 6000 });

  const result = fixture.run(['--version']);
  await waitFor(() => fixture.cachedRegistry()?.failureCategory, 7000);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
  assert.equal(fixture.cachedRegistry().failureCategory, 'timeout');
});

test('a header error at the five-second deadline is recorded as a timeout', async t => {
  const fixture = createFixture(t);
  fixture.registry({ error: 'offline', delayMs: 5000 });

  const result = fixture.run(['--version']);
  await waitFor(() => fixture.cachedRegistry()?.failureCategory, 7000);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
  assert.equal(fixture.cachedRegistry().failureCategory, 'timeout');
});

test('a response body aborted at the deadline is recorded as a timeout', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12', bodyAbortAware: true });

  const result = fixture.run(['--version']);
  await waitFor(() => fixture.cachedRegistry()?.failureCategory, 7000);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
  assert.equal(fixture.cachedRegistry().failureCategory, 'timeout');
});

test('an HTTP 503 with an open body closes the worker and connection while preserving the last success', async t => {
  const fixture = createFixture(t);
  fixture.cache({ registry: { version: '1.2.0-experimental.12', checkedAt: 1000000000, lease: { token: 'test-worker' } } });
  const worker = await startRegistryWorker(t, fixture, response => {
    response.writeHead(503);
    response.write('Unavailable');
  });

  const result = await worker.finished;
  await waitFor(() => worker.connectionClosed());
  const registry = fixture.cachedRegistry();

  assert.equal(result.status, 0);
  assert.equal(result.signal, null);
  assert.equal(result.stdout, '');
  assert.equal(result.stderr, '');
  assert.ok(result.elapsed < 3000, `Worker took ${result.elapsed} ms`);
  assert.equal(registry.failureCategory, 'http');
  assert.equal(registry.version, '1.2.0-experimental.12');
  assert.equal(registry.checkedAt, 1000000000);
  assert.equal(registry.consecutiveFailures, 1);
  assert.equal(registry.lease, undefined);
});

test('a successful registry check is saved before the worker exits despite pending operations', async t => {
  const fixture = createFixture(t);
  fixture.cache({
    registry: {
      failedAt: 1000000000,
      failureCategory: 'http',
      consecutiveFailures: 2,
      nextAttemptAt: 1000300000,
      lease: { token: 'test-worker' },
    },
  });
  const worker = await startRegistryWorker(
    t,
    fixture,
    response => {
      response.end(JSON.stringify({ experimental: '1.2.0-experimental.13' }));
    },
    'setInterval(() => {}, 60000);',
  );

  const result = await worker.finished;
  await waitFor(() => worker.connectionClosed());
  const registry = fixture.cachedRegistry();

  assert.equal(result.status, 0);
  assert.equal(result.signal, null);
  assert.equal(result.stdout, '');
  assert.equal(result.stderr, '');
  assert.ok(result.elapsed < 3000, `Worker took ${result.elapsed} ms`);
  assert.equal(registry.version, '1.2.0-experimental.13');
  assert.ok(Number.isFinite(registry.checkedAt));
  assert.equal(registry.consecutiveFailures, 0);
  assert.equal(registry.failedAt, undefined);
  assert.equal(registry.failureCategory, undefined);
  assert.equal(registry.nextAttemptAt, undefined);
  assert.equal(registry.lease, undefined);
});

test('a stalled real response body times out and closes the worker despite pending operations', async t => {
  const fixture = createFixture(t);
  fixture.cache({ registry: { version: '1.2.0-experimental.12', checkedAt: 1000000000, lease: { token: 'test-worker' } } });
  const worker = await startRegistryWorker(
    t,
    fixture,
    response => {
      response.writeHead(200);
      response.write('{"experimental":');
    },
    'setInterval(() => {}, 60000);',
  );

  const result = await worker.finished;
  await waitFor(() => worker.connectionClosed());
  const registry = fixture.cachedRegistry();

  assert.equal(result.status, 0);
  assert.equal(result.signal, null);
  assert.equal(result.stdout, '');
  assert.equal(result.stderr, '');
  assert.ok(result.elapsed >= 5000, `Worker took ${result.elapsed} ms`);
  assert.ok(result.elapsed < 10000, `Worker took ${result.elapsed} ms`);
  assert.equal(registry.failureCategory, 'timeout');
  assert.equal(registry.version, '1.2.0-experimental.12');
  assert.equal(registry.checkedAt, 1000000000);
  assert.equal(registry.consecutiveFailures, 1);
  assert.equal(registry.lease, undefined);
});

test('a cache write failure leaves the previous state intact and the worker exits silently despite pending operations', async t => {
  const fixture = createFixture(t);
  const previous = { version: '1.2.0-experimental.12', checkedAt: 1000000000, lease: { token: 'test-worker' } };
  fixture.cache({ registry: previous });
  mkdirSync(join(fixture.home, '.cache/seed4j-cli/update-notifications.json.lock'));
  const worker = await startRegistryWorker(
    t,
    fixture,
    response => {
      response.end(JSON.stringify({ experimental: '1.2.0-experimental.13' }));
    },
    'setInterval(() => {}, 60000);',
  );

  const result = await worker.finished;
  await waitFor(() => worker.connectionClosed());

  assert.equal(result.status, 0);
  assert.equal(result.signal, null);
  assert.equal(result.stdout, '');
  assert.equal(result.stderr, '');
  assert.ok(result.elapsed < 3000, `Worker took ${result.elapsed} ms`);
  assert.deepEqual(fixture.cachedRegistry(), previous);
  assert.deepEqual(readdirSync(join(fixture.home, '.cache/seed4j-cli')).sort(), [
    'update-notifications.json',
    'update-notifications.json.lock',
  ]);
});

test('completion, skill installation, and unsuccessful commands suppress notices', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });
  fixture.bundledSkill('Bundled skill\n');
  const skill = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(skill, { recursive: true });
  writeFileSync(join(skill, 'SKILL.md'), 'Modified skill\n');

  const completion = fixture.run(['completion', 'bash']);
  const install = fixture.run(['skill', 'install']);
  const failed = fixture.run(['--version'], { FAKE_JAVA_EXIT_CODE: '2' });

  assert.equal(completion.stderr, '');
  assert.equal(install.stderr, '');
  assert.equal(failed.status, 2);
  assert.equal(failed.stderr, '');
});

test('a root debug option before completion still suppresses notices', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');

  const result = fixture.run(['--debug', 'completion', 'bash']);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
  assert.equal(result.stderr, '');
});

test('root debug boolean assignments before completion suppress notices and reach Java unchanged', t => {
  for (const option of ['--debug=true', '--debug=false', '--debug=TRUE', '--debug=FALSE', '--debug=TrUe', '--debug=FaLsE', '--debug=']) {
    const fixture = createFixture(t);
    fixture.registry({ experimental: '1.2.0-experimental.12' });
    fixture.bundledSkill('Bundled skill\n');
    const local = join(fixture.project, '.agents/skills/seed4j-cli');
    mkdirSync(local, { recursive: true });
    writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');
    const javaArgs = join(fixture.root, 'java-args.json');

    const result = fixture.run([option, 'completion', 'bash'], { FAKE_JAVA_ARGS_LOG: javaArgs });

    assert.equal(result.status, 0, result.stderr);
    assert.equal(result.stdout, 'Java result\n');
    assert.equal(result.stderr, '');
    assert.deepEqual(JSON.parse(readFileSync(javaArgs, 'utf8')).slice(-3), [option, 'completion', 'bash']);
  }
});

test('a root debug option before skill installation suppresses notices and reaches Java unchanged', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');
  const javaArgs = join(fixture.root, 'java-args.json');

  const result = fixture.run(['--debug', 'skill', 'install'], { FAKE_JAVA_ARGS_LOG: javaArgs });

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
  assert.equal(result.stderr, '');
  assert.deepEqual(JSON.parse(readFileSync(javaArgs, 'utf8')).slice(-3), ['--debug', 'skill', 'install']);
});

test('root debug boolean assignments before skill installation suppress notices and reach Java unchanged', t => {
  for (const option of ['--debug=true', '--debug=false', '--debug=TRUE', '--debug=FALSE', '--debug=TrUe', '--debug=FaLsE', '--debug=']) {
    const fixture = createFixture(t);
    fixture.registry({ experimental: '1.2.0-experimental.12' });
    fixture.bundledSkill('Bundled skill\n');
    const local = join(fixture.project, '.agents/skills/seed4j-cli');
    mkdirSync(local, { recursive: true });
    writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');
    const javaArgs = join(fixture.root, 'java-args.json');

    const result = fixture.run([option, 'skill', 'install'], { FAKE_JAVA_ARGS_LOG: javaArgs });

    assert.equal(result.status, 0, result.stderr);
    assert.equal(result.stdout, 'Java result\n');
    assert.equal(result.stderr, '');
    assert.deepEqual(JSON.parse(readFileSync(javaArgs, 'utf8')).slice(-3), [option, 'skill', 'install']);
  }
});

test('local and user-level skill differences have separate notices and refresh actions', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  const global = join(fixture.home, '.agents/skills/seed4j-cli');
  for (const destination of [local, global]) {
    mkdirSync(destination, { recursive: true });
    writeFileSync(join(destination, 'SKILL.md'), 'Modified skill\n');
  }

  const first = fixture.run(['--version']);
  const repeated = fixture.run(['--version']);

  assert.match(first.stderr, new RegExp(local));
  assert.match(first.stderr, new RegExp(global));
  assert.match(first.stderr, /run seed4j skill install to refresh/);
  assert.match(first.stderr, /run seed4j skill install --global to refresh/);
  assert.equal(repeated.stderr, '');
  assert.equal(readFileSync(join(local, 'SKILL.md'), 'utf8'), 'Modified skill\n');
  assert.equal(readFileSync(join(global, 'SKILL.md'), 'utf8'), 'Modified skill\n');
});

test('both global skill notices identify the Java home instead of the Node home', t => {
  const fixture = createFixture(t);
  fixture.cache({ registry: { version: '1.2.0-experimental.3', checkedAt: Date.now() } });
  fixture.bundledSkill('Bundled skill\n');
  const javaHome = join(fixture.root, 'java home = override');
  const paths = ['.agents/skills/seed4j-cli', '.claude/skills/seed4j-cli'];
  for (const path of paths) {
    for (const [base, content] of [
      [javaHome, 'Modified Java home skill\n'],
      [fixture.home, 'Different Node home skill\n'],
    ]) {
      const destination = join(base, path);
      mkdirSync(destination, { recursive: true });
      writeFileSync(join(destination, 'SKILL.md'), content);
    }
  }

  const result = fixture.run(['--version'], { FAKE_JAVA_HOME: javaHome });

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout, 'Java result\n');
  assert.equal(
    result.stderr,
    `Seed4J CLI skill at ${join(javaHome, paths[0])} differs from the bundled skill. After this work, run seed4j skill install --global to refresh it.\n`
      + `Seed4J CLI skill at ${join(javaHome, paths[1])} differs from the bundled skill. After this work, run seed4j skill install --claude --global to refresh it.\n`,
  );
  for (const path of paths) {
    assert.equal(readFileSync(join(javaHome, path, 'SKILL.md'), 'utf8'), 'Modified Java home skill\n');
    assert.equal(readFileSync(join(fixture.home, path, 'SKILL.md'), 'utf8'), 'Different Node home skill\n');
  }
});

for (const javaHome of ['', 'relative-home']) {
  test(`an ${javaHome ? 'unusable' : 'absent'} Java home leaves project and npm release notices available`, t => {
    const fixture = createFixture(t);
    fixture.cache({ registry: { version: '1.2.0-experimental.12', checkedAt: Date.now() } });
    fixture.bundledSkill('Bundled skill\n');
    const projectSkill = join(fixture.project, '.claude/skills/seed4j-cli');
    const nodeSkill = join(fixture.home, '.agents/skills/seed4j-cli');
    for (const destination of [projectSkill, nodeSkill, join(fixture.project, 'relative-home/.agents/skills/seed4j-cli')]) {
      mkdirSync(destination, { recursive: true });
      writeFileSync(join(destination, 'SKILL.md'), 'Modified skill\n');
    }

    const result = fixture.run(['--version'], { FAKE_JAVA_HOME: javaHome });

    assert.equal(result.status, 0, result.stderr);
    assert.equal(result.stdout, 'Java result\n');
    assert.equal(
      result.stderr,
      'Seed4J CLI 1.2.0-experimental.3: experimental version 1.2.0-experimental.12 is available after this work. Run npm install -g seed4j-cli@experimental to update later.\n'
        + `Seed4J CLI skill at ${projectSkill} differs from the bundled skill. After this work, run seed4j skill install --claude to refresh it.\n`,
    );
  });
}

for (const [scope, changed, current, action] of [
  ['project', '.agents/skills/seed4j-cli', '.claude/skills/seed4j-cli', 'seed4j skill install'],
  ['project', '.claude/skills/seed4j-cli', '.agents/skills/seed4j-cli', 'seed4j skill install --claude'],
  ['home', '.agents/skills/seed4j-cli', '.claude/skills/seed4j-cli', 'seed4j skill install --global'],
  ['home', '.claude/skills/seed4j-cli', '.agents/skills/seed4j-cli', 'seed4j skill install --claude --global'],
]) {
  test(`a changed ${scope} ${changed} skill reports its exact refresh command`, t => {
    const fixture = createFixture(t);
    fixture.registry({ experimental: '1.2.0-experimental.3' });
    fixture.bundledSkill('Bundled skill\n');
    const changedDestination = join(fixture[scope], changed);
    const currentDestination = join(fixture[scope], current);
    mkdirSync(changedDestination, { recursive: true });
    mkdirSync(currentDestination, { recursive: true });
    writeFileSync(join(changedDestination, 'SKILL.md'), 'Modified skill\n');
    writeFileSync(join(currentDestination, 'SKILL.md'), 'Bundled skill\n');

    const result = fixture.run(['--version']);

    assert.equal(result.status, 0, result.stderr);
    assert.equal(result.stdout, 'Java result\n');
    assert.equal(
      result.stderr,
      `Seed4J CLI skill at ${changedDestination} differs from the bundled skill. After this work, run ${action} to refresh it.\n`,
    );
    assert.equal(readFileSync(join(changedDestination, 'SKILL.md'), 'utf8'), 'Modified skill\n');
    assert.equal(readFileSync(join(currentDestination, 'SKILL.md'), 'utf8'), 'Bundled skill\n');
  });
}

test('two changed project skills are both reported at most once per rolling day', t => {
  const fixture = createFixture(t);
  const firstCheck = 1_000_000_000;
  const day = 24 * 60 * 60 * 1000;
  fixture.cache({ registry: { version: '1.2.0-experimental.3', checkedAt: firstCheck } });
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const standard = join(fixture.project, '.agents/skills/seed4j-cli');
  const claude = join(fixture.project, '.claude/skills/seed4j-cli');
  for (const destination of [standard, claude]) {
    mkdirSync(destination, { recursive: true });
    writeFileSync(join(destination, 'SKILL.md'), 'Modified skill\n');
  }
  const expected =
    `Seed4J CLI skill at ${standard} differs from the bundled skill. After this work, run seed4j skill install to refresh it.\n`
    + `Seed4J CLI skill at ${claude} differs from the bundled skill. After this work, run seed4j skill install --claude to refresh it.\n`;

  const first = fixture.run(['--version'], { TEST_NOW: String(firstCheck) });
  const suppressed = fixture.run(['--version'], { TEST_NOW: String(firstCheck + day - 1) });
  const eligible = fixture.run(['--version'], { TEST_NOW: String(firstCheck + day) });

  assert.equal(first.status, 0, first.stderr);
  assert.equal(first.stderr, expected);
  assert.equal(suppressed.status, 0, suppressed.stderr);
  assert.equal(suppressed.stderr, '');
  assert.equal(eligible.status, 0, eligible.stderr);
  assert.equal(eligible.stderr, expected);
  assert.equal(readFileSync(join(standard, 'SKILL.md'), 'utf8'), 'Modified skill\n');
  assert.equal(readFileSync(join(claude, 'SKILL.md'), 'utf8'), 'Modified skill\n');
});

test('missing and extra skill files are detected while an absent skill is ignored', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill({ 'SKILL.md': 'Bundled skill\n', 'references/usage.md': 'Usage\n' });
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Bundled skill\n');
  writeFileSync(join(local, 'extra.md'), 'Extra\n');

  const result = fixture.run(['--version']);

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /differs from the bundled skill/);
  assert.deepEqual(readdirSync(local).sort(), ['SKILL.md', 'extra.md']);
  assert.equal(result.stderr.includes('--global'), false);
});

test('concurrent invocations claim one notice for the same experimental release', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });

  const results = await Promise.all([fixture.runAsync(['--version']), fixture.runAsync(['--version'])]);

  assert.deepEqual(
    results.map(result => result.status),
    [0, 0],
  );
  assert.equal(results.filter(result => result.stderr.includes('experimental.12')).length, 1);
});

test('concurrent invocations reserve only one registry lookup', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12', delayMs: 500 });

  const results = await Promise.all([fixture.runAsync(['--version']), fixture.runAsync(['--version'])]);
  await waitFor(() => fixture.cachedRegistry()?.version === '1.2.0-experimental.12');

  assert.deepEqual(
    results.map(result => result.status),
    [0, 0],
  );
  assert.equal(fixture.registryCalls(), 1);
});

test('an expired reservation can be replaced without an older worker overwriting its result', async t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12', delayMs: 1200 });

  const first = fixture.run(['--version'], { TEST_NOW: '1000000000' });
  await waitFor(() => fixture.registryCalls() === 1);
  fixture.registry({ experimental: '1.2.0-experimental.13' });
  const second = fixture.run(['--version'], { TEST_NOW: '1000030000' });
  await waitFor(() => fixture.cachedRegistry()?.version === '1.2.0-experimental.13');
  await new Promise(resolve => setTimeout(resolve, 1300));

  assert.equal(first.status, 0, first.stderr);
  assert.equal(second.status, 0, second.stderr);
  assert.equal(fixture.registryCalls(), 2);
  assert.equal(fixture.cachedRegistry().version, '1.2.0-experimental.13');
});

test('the stable npm channel does not perform notification checks', t => {
  const fixture = createFixture(t);
  fixture.version('1.2.0');
  fixture.registry({ experimental: '1.3.0-experimental.1' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');

  const result = fixture.run(['--version']);

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
});

test('a successful result expires after six hours and survives a failed refresh', async t => {
  const fixture = createFixture(t);
  fixture.cache({ registry: { version: '1.2.0-experimental.12', checkedAt: 1000000000 } });
  fixture.registry({ error: 'offline' });

  const fresh = fixture.run(['--version'], { TEST_NOW: '1021599999' });
  const expired = fixture.run(['--version'], { TEST_NOW: '1021600000' });
  await waitFor(() => fixture.cachedRegistry()?.failureCategory === 'network');

  assert.match(fresh.stderr, /experimental\.12/);
  assert.equal(expired.status, 0, expired.stderr);
  assert.equal(expired.stderr, '');
  assert.equal(fixture.cachedRegistry().version, '1.2.0-experimental.12');
  assert.equal(fixture.cachedRegistry().checkedAt, 1000000000);
  assert.equal(fixture.cachedRegistry().failureCategory, 'network');
  assert.equal(fixture.registryCalls(), 1);
});

test('a signaled Java process propagates its signal without notices', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });

  const result = fixture.run(['--version'], { FAKE_JAVA_SIGNAL: 'SIGTERM' });

  assert.equal(result.status, null);
  assert.equal(result.signal, 'SIGTERM');
  assert.equal(result.stderr, '');
});

test('an unreadable skill destination does not produce a confident difference notice', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');
  chmodSync(local, 0o000);
  let result;
  try {
    result = fixture.run(['--version']);
  } finally {
    chmodSync(local, 0o700);
  }

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
});

test('a symlink inside a skill is reported without reading its target', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  const external = join(fixture.root, 'external.md');
  writeFileSync(external, 'External content\n');
  symlinkSync(external, join(local, 'SKILL.md'));

  const result = fixture.run(['--version']);

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /differs from the bundled skill/);
  assert.equal(readFileSync(external, 'utf8'), 'External content\n');
});

test('a skill file replaced with a symlink during inspection is never read through the link', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');
  const external = join(fixture.root, 'external.md');
  writeFileSync(external, 'Bundled skill\n');

  const result = fixture.run(['--version'], { SWAP_SKILL_FILE: join(local, 'SKILL.md'), SWAP_SKILL_TARGET: external });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /differs from the bundled skill/);
  assert.equal(readFileSync(external, 'utf8'), 'Bundled skill\n');
});

test('a skill root replaced with a symlink during inspection is never traversed', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Modified skill\n');
  const external = join(fixture.root, 'external-skill');
  mkdirSync(external);
  writeFileSync(join(external, 'SKILL.md'), 'Bundled skill\n');

  const result = fixture.run(['--version'], { SWAP_SKILL_ROOT: local, SWAP_SKILL_TARGET: external });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /differs from the bundled skill/);
  assert.equal(readFileSync(join(external, 'SKILL.md'), 'utf8'), 'Bundled skill\n');
});

test('a cached experimental version dated in the future is ignored', t => {
  const fixture = createFixture(t);
  fixture.registry({ error: 'offline' });
  fixture.cache({ registry: { version: '1.2.0-experimental.12', checkedAt: 2000000000 } });

  const result = fixture.run(['--version'], { TEST_NOW: '1000000000' });

  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stderr, '');
  assert.equal(fixture.registryCalls(), 1);
});

test('a registry failure dated in the future does not suppress a new lookup', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.12' });
  fixture.cache({ registry: { failedAt: 2000000000 } });

  const result = fixture.run(['--version'], { TEST_NOW: '1000000000' });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /experimental\.12/);
  assert.equal(fixture.registryCalls(), 1);
});

test('a legacy failedAt waits one minute before retrying', async t => {
  const fixture = createFixture(t);
  fixture.cache({ registry: { failedAt: 1000000000 } });
  fixture.registry({ experimental: '1.2.0-experimental.12' });

  const waiting = fixture.run(['--version'], { TEST_NOW: '1000059999' });
  const retried = fixture.run(['--version'], { TEST_NOW: '1000060000' });
  await waitFor(() => fixture.cachedRegistry()?.version === '1.2.0-experimental.12');

  assert.equal(waiting.status, 0, waiting.stderr);
  assert.equal(waiting.stderr, '');
  assert.equal(retried.status, 0, retried.stderr);
  assert.equal(fixture.registryCalls(), 1);
  assert.equal(fixture.cachedRegistry().consecutiveFailures, 0);
});

test('a Windows-style invocation reports changed local and global skill trees', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  const global = join(fixture.home, '.agents/skills/seed4j-cli');
  for (const destination of [local, global]) {
    mkdirSync(destination, { recursive: true });
    writeFileSync(join(destination, 'SKILL.md'), 'Changed skill\n');
  }

  const result = fixture.run(['--version'], { TEST_PLATFORM: 'win32' });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /seed4j skill install to refresh/);
  assert.match(result.stderr, /seed4j skill install --global to refresh/);
});

test('a Windows-style invocation ignores an identical skill and detects missing or extra files', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill({ 'SKILL.md': 'Bundled skill\n', 'references/usage.md': 'Usage\n' });
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(join(local, 'references'), { recursive: true });
  writeFileSync(join(local, 'SKILL.md'), 'Bundled skill\n');
  writeFileSync(join(local, 'references/usage.md'), 'Usage\n');

  const identical = fixture.run(['--version'], { TEST_PLATFORM: 'win32' });
  require('node:fs').unlinkSync(join(local, 'references/usage.md'));
  writeFileSync(join(local, 'extra.md'), 'Extra\n');
  const different = fixture.run(['--version'], { TEST_PLATFORM: 'win32' });

  assert.equal(identical.status, 0, identical.stderr);
  assert.equal(identical.stderr, '');
  assert.match(different.stderr, /differs from the bundled skill/);
});

test('a Windows-style invocation reports a static symlink without reading its target', t => {
  const fixture = createFixture(t);
  fixture.registry({ experimental: '1.2.0-experimental.3' });
  fixture.bundledSkill('Bundled skill\n');
  const local = join(fixture.project, '.agents/skills/seed4j-cli');
  mkdirSync(local, { recursive: true });
  const external = join(fixture.root, 'external.md');
  writeFileSync(external, 'Bundled skill\n');
  symlinkSync(external, join(local, 'SKILL.md'));

  const result = fixture.run(['--version'], { TEST_PLATFORM: 'win32' });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stderr, /differs from the bundled skill/);
  assert.equal(readFileSync(external, 'utf8'), 'Bundled skill\n');
});

async function startRegistryWorker(t, fixture, respond, preloadContent = '') {
  let connectionClosed = false;
  const server = createServer((request, response) => {
    request.socket.once('close', () => {
      connectionClosed = true;
    });
    respond(response);
  });
  t.after(() => {
    server.closeAllConnections();
    server.close();
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const preload = join(fixture.root, 'real-fetch.cjs');
  writeFileSync(
    preload,
    `const realFetch = globalThis.fetch;
globalThis.fetch = (url, options) => {
  if (url !== ${JSON.stringify(registryDistTagsUrl)}) throw new Error('Unexpected registry URL');
  return realFetch('http://127.0.0.1:${server.address().port}/dist-tags', options);
};
${preloadContent}
`,
  );
  const started = performance.now();
  const child = spawn(
    process.execPath,
    [
      '--require',
      preload,
      join(fixture.packageRoot, 'bin/update-notification-worker.js'),
      join(fixture.home, '.cache/seed4j-cli/update-notifications.json'),
      'test-worker',
    ],
    { env: { ...process.env, NODE_OPTIONS: '' } },
  );
  t.after(() => child.kill());
  const finished = new Promise((resolve, reject) => {
    let stdout = '';
    let stderr = '';
    const guard = setTimeout(() => child.kill('SIGKILL'), 11000);
    child.stdout.on('data', chunk => {
      stdout += chunk;
    });
    child.stderr.on('data', chunk => {
      stderr += chunk;
    });
    child.on('error', reject);
    child.on('close', (status, signal) => {
      clearTimeout(guard);
      resolve({ status, signal, stdout, stderr, elapsed: performance.now() - started });
    });
  });
  return { finished, connectionClosed: () => connectionClosed };
}

function createFixture(t) {
  const root = mkdtempSync(join(tmpdir(), 'seed4j-notifications-'));
  t.after(() => require('node:fs').rmSync(root, { recursive: true, force: true }));
  const packageRoot = join(root, 'package');
  const bin = join(packageRoot, 'bin');
  const commands = join(root, 'commands');
  const home = join(root, 'home');
  const project = join(root, 'project');
  for (const directory of [bin, commands, home, project]) mkdirSync(directory, { recursive: true });
  copyFileSync(join(repositoryRoot, 'bin/seed4j.js'), join(bin, 'seed4j.js'));
  copyFileSync(join(repositoryRoot, 'bin/update-notifications.js'), join(bin, 'update-notifications.js'));
  copyFileSync(join(repositoryRoot, 'bin/update-notification-worker.js'), join(bin, 'update-notification-worker.js'));
  writeFileSync(join(packageRoot, 'package.json'), JSON.stringify({ name: 'seed4j-cli', version: '1.2.0-experimental.3' }));
  const java = join(commands, 'java');
  writeFileSync(
    java,
    `#!${process.execPath}
const args = process.argv.slice(2);
if (args[0] === '-XshowSettings:properties' && args[1] === '--version') {
  const home = process.env.FAKE_JAVA_HOME ?? process.env.HOME;
  console.error('Property settings:\\n    java.vendor = Test JVM');
  if (home) console.error('    user.home = ' + home);
  console.log('openjdk 25.0.2');
} else if (args[0] === '--version') {
  console.log('openjdk 25.0.2');
} else {
  if (process.env.FAKE_JAVA_ARGS_LOG) require('node:fs').writeFileSync(process.env.FAKE_JAVA_ARGS_LOG, JSON.stringify(args));
  setTimeout(() => {
    if (process.env.FAKE_JAVA_SIGNAL) process.kill(process.pid, process.env.FAKE_JAVA_SIGNAL);
    else {
      console.log('Java result');
      process.exit(Number(process.env.FAKE_JAVA_EXIT_CODE || 0));
    }
  }, Number(process.env.FAKE_JAVA_DELAY_MS || 100));
}
`,
  );
  chmodSync(java, 0o755);
  const registryFile = join(root, 'registry.json');
  const registryLog = join(root, 'registry-calls');
  const preload = join(root, 'preload.cjs');
  writeFileSync(
    preload,
    `globalThis.fetch = async (url, { signal } = {}) => { require('node:fs').appendFileSync(${JSON.stringify(registryLog)}, url + '\\n'); const value = JSON.parse(require('node:fs').readFileSync(${JSON.stringify(registryFile)}, 'utf8')); if (value.delayMs) await new Promise((resolve, reject) => { const timer = setTimeout(resolve, value.delayMs); signal?.addEventListener('abort', () => { clearTimeout(timer); reject(new Error('aborted')); }, { once: true }); }); if (value.error) throw new Error(value.error); return { ok: url === ${JSON.stringify(registryDistTagsUrl)} && value.status !== 500, json: async () => { if (value.bodyDelayMs) await new Promise(resolve => setTimeout(resolve, value.bodyDelayMs)); if (value.malformedBody) throw new SyntaxError('Malformed JSON'); return value; } }; }; if (process.env.TEST_NOW) Date.now = () => Number(process.env.TEST_NOW); if (process.env.SWAP_SKILL_FILE) { const fs = require('node:fs'); const original = fs.readdirSync; fs.readdirSync = (...args) => { const result = original(...args); if (process.env.SWAP_SKILL_FILE && fs.realpathSync(args[0]) === require('node:path').dirname(process.env.SWAP_SKILL_FILE)) { const path = process.env.SWAP_SKILL_FILE; fs.renameSync(path, process.env.SWAP_SKILL_TARGET + '.original'); fs.symlinkSync(process.env.SWAP_SKILL_TARGET, path); delete process.env.SWAP_SKILL_FILE; } return result; }; }\n`,
  );
  require('node:fs').appendFileSync(
    preload,
    `if (process.env.SWAP_SKILL_ROOT) { const fs = require('node:fs'); const original = fs.lstatSync; fs.lstatSync = (...args) => { const stat = original(...args); if (process.env.SWAP_SKILL_ROOT && args[0] === process.env.SWAP_SKILL_ROOT) { fs.renameSync(args[0], process.env.SWAP_SKILL_TARGET + '.original'); fs.symlinkSync(process.env.SWAP_SKILL_TARGET, args[0]); delete process.env.SWAP_SKILL_ROOT; } return stat; }; }\n`,
  );
  require('node:fs').appendFileSync(
    preload,
    `if (process.env.TEST_PLATFORM) { require('node:path'); Object.defineProperty(process, 'platform', { value: process.env.TEST_PLATFORM }); }\n`,
  );
  require('node:fs').appendFileSync(
    preload,
    `if (process.env.STDERR_WRITE_ERROR) { const fs = require('node:fs'); const original = fs.writeSync; fs.writeSync = (fd, ...args) => { if (fd === 2) { const error = new Error('stderr unavailable'); error.code = process.env.STDERR_WRITE_ERROR; throw error; } return original(fd, ...args); }; }\n`,
  );
  require('node:fs').appendFileSync(
    preload,
    `if (process.env.WORKER_SPAWN_ERROR) { const childProcess = require('node:child_process'); const original = childProcess.spawn; childProcess.spawn = (command, ...args) => { if (command === process.execPath) throw new Error('Worker unavailable'); return original(command, ...args); }; }\n`,
  );
  require('node:fs').appendFileSync(
    preload,
    `const originalFetch = globalThis.fetch; globalThis.fetch = async (...args) => { const response = await originalFetch(...args); if (!JSON.parse(require('node:fs').readFileSync(${JSON.stringify(registryFile)}, 'utf8')).bodyAbortAware) return response; return { ...response, json: () => new Promise((resolve, reject) => args[1].signal.addEventListener('abort', () => reject(new Error('aborted')), { once: true })) }; };\n`,
  );
  return {
    registry: value => writeFileSync(registryFile, JSON.stringify(value)),
    cache: value => {
      const cacheDirectory = join(home, '.cache/seed4j-cli');
      mkdirSync(cacheDirectory, { recursive: true });
      writeFileSync(join(cacheDirectory, 'update-notifications.json'), JSON.stringify(value));
    },
    version: value => writeFileSync(join(packageRoot, 'package.json'), JSON.stringify({ name: 'seed4j-cli', version: value })),
    registryRequests: () => readFileSync(registryLog, 'utf8').trim().split('\n'),
    registryCalls: () => readFileSync(registryLog, 'utf8').trim().split('\n').length,
    cachedRegistry: () => JSON.parse(readFileSync(join(home, '.cache/seed4j-cli/update-notifications.json'), 'utf8')).registry,
    bundledSkill: content => {
      mkdirSync(join(packageRoot, 'dist'), { recursive: true });
      const files = typeof content === 'string' ? { 'SKILL.md': content } : content;
      const directories = [...new Set(Object.keys(files).flatMap(path => path.split('/').slice(0, -1)))].filter(Boolean);
      writeFileSync(
        join(packageRoot, 'dist/skill-manifest.json'),
        JSON.stringify({
          directories,
          files: Object.fromEntries(Object.entries(files).map(([path, value]) => [path, createHash('sha256').update(value).digest('hex')])),
        }),
      );
    },
    run: (args, extraEnvironment = {}) =>
      spawnSync(process.execPath, [join(bin, 'seed4j.js'), ...args], {
        cwd: project,
        encoding: 'utf8',
        env: { ...process.env, HOME: home, USERPROFILE: home, PATH: commands, NODE_OPTIONS: `--require=${preload}`, ...extraEnvironment },
      }),
    runAsync: args =>
      new Promise(resolveResult => {
        const child = spawn(process.execPath, [join(bin, 'seed4j.js'), ...args], {
          cwd: project,
          env: { ...process.env, HOME: home, USERPROFILE: home, PATH: commands, NODE_OPTIONS: `--require=${preload}` },
        });
        let stderr = '';
        child.stderr.on('data', chunk => {
          stderr += chunk;
        });
        child.on('close', status => resolveResult({ status, stderr }));
      }),
    root,
    packageRoot,
    home,
    project,
  };
}

async function waitFor(predicate, timeout = 3000) {
  const deadline = performance.now() + timeout;
  while (performance.now() < deadline) {
    try {
      if (predicate()) return;
    } catch {
      // Cache may not exist while the worker is running.
    }
    await new Promise(resolve => setTimeout(resolve, 25));
  }
  assert.fail('Timed out waiting for the notification cache');
}
