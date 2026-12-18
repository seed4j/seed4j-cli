const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const { createHash } = require('node:crypto');
const { lstatSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, symlinkSync, writeFileSync } = require('node:fs');
const { EOL, tmpdir } = require('node:os');
const { join, relative, resolve, sep } = require('node:path');

const repositoryRoot = resolve(__dirname, '..');
const npmCommand = process.platform === 'win32' ? 'npm.cmd' : 'npm';
const temporaryRoot = mkdtempSync(join(tmpdir(), 'seed4j-cli-packed-skill-'));
let tarballPath;

try {
  const pack = run(npmCommand, ['pack', '--silent', '--ignore-scripts'], repositoryRoot);
  tarballPath = resolve(repositoryRoot, pack.stdout.trim().split(/\r?\n/).at(-1));
  const prefix = join(temporaryRoot, 'prefix');
  run(npmCommand, ['install', '--global', '--offline', '--ignore-scripts', '--prefix', prefix, tarballPath], repositoryRoot);

  const seed4j = process.platform === 'win32' ? join(prefix, 'seed4j.cmd') : join(prefix, 'bin/seed4j');
  const packageRoot = process.platform === 'win32' ? join(prefix, 'node_modules/seed4j-cli') : join(prefix, 'lib/node_modules/seed4j-cli');
  const jar = join(repositoryRoot, 'dist/seed4j-cli.jar');
  const skillManifest = JSON.parse(readFileSync(join(repositoryRoot, 'dist/skill-manifest.json'), 'utf8'));
  assert.deepEqual(JSON.parse(readFileSync(join(packageRoot, 'dist/skill-manifest.json'), 'utf8')), skillManifest);
  assert.deepEqual(skillManifest.directories, ['references']);
  assert.deepEqual(Object.keys(skillManifest.files).sort(), [
    'SKILL.md',
    'references/applying-modules.md',
    'references/module-set-planning.md',
  ]);
  const jarSkills = run('jar', ['tf', jar], repositoryRoot)
    .stdout.split(/\r?\n/)
    .filter(entry => entry.startsWith('BOOT-INF/classes/skills/'))
    .map(entry => entry.slice('BOOT-INF/classes/skills/'.length))
    .filter(Boolean);
  assert.deepEqual(
    jarSkills.sort(),
    ['seed4j-cli/', 'seed4j-cli/references/', ...Object.keys(skillManifest.files).map(path => `seed4j-cli/${path}`)].sort(),
  );

  const jarProject = join(temporaryRoot, 'jar-project');
  const jarHome = join(temporaryRoot, 'jar-home');
  for (const directory of [jarProject, jarHome]) mkdirSync(directory);
  for (const [options, destination] of [
    [['--claude'], join(jarProject, '.claude/skills/seed4j-cli')],
    [['--claude', '--global'], join(jarHome, '.claude/skills/seed4j-cli')],
  ]) {
    const result = run('java', [`-Duser.home=${jarHome}`, '-jar', jar, 'skill', 'install', ...options], jarProject);
    assert.equal(result.stdout, `Installed Seed4J CLI skill at ${destination}.${EOL}`);
    assert.deepEqual(skillTree(destination), skillManifest);
  }
  assert.deepEqual(readdirSync(jarProject), ['.claude']);
  assert.deepEqual(readdirSync(jarHome), ['.claude']);

  const javaHome = join(temporaryRoot, 'java home = override');
  const nodeHome = join(temporaryRoot, 'node-home');
  const localProject = join(temporaryRoot, 'local-project');
  const globalWorkingDirectory = join(temporaryRoot, 'global-working-directory');
  for (const directory of [javaHome, nodeHome, localProject, globalWorkingDirectory]) mkdirSync(directory);
  const javaOptions = `-Duser.home="${javaHome}"`;
  const environment = { ...process.env, HOME: nodeHome, JAVA_TOOL_OPTIONS: javaOptions, USERPROFILE: nodeHome };
  const targets = [
    { cwd: localProject, destination: join(localProject, '.agents/skills/seed4j-cli'), command: 'seed4j skill install' },
    { cwd: globalWorkingDirectory, destination: join(javaHome, '.agents/skills/seed4j-cli'), command: 'seed4j skill install --global' },
    { cwd: localProject, destination: join(localProject, '.claude/skills/seed4j-cli'), command: 'seed4j skill install --claude' },
    {
      cwd: globalWorkingDirectory,
      destination: join(javaHome, '.claude/skills/seed4j-cli'),
      command: 'seed4j skill install --claude --global',
    },
  ];
  for (const target of targets) {
    const result = runSkillCommand(seed4j, target.command, target.cwd, environment);
    assert.equal(result.stdout, `Installed Seed4J CLI skill at ${target.destination}.${EOL}`);
    assert.deepEqual(skillTree(target.destination), skillManifest);
  }
  assert.deepEqual(readdirSync(globalWorkingDirectory), []);
  assertCanonicalSkill(targets[0].destination);

  const nodeDestinations = [join(nodeHome, '.agents/skills/seed4j-cli'), join(nodeHome, '.claude/skills/seed4j-cli')];
  for (const destination of nodeDestinations) {
    mkdirSync(destination, { recursive: true });
    writeFileSync(join(destination, 'SKILL.md'), 'Unrelated Node home skill\n');
  }

  const metadataFile = join(packageRoot, 'package.json');
  const metadata = JSON.parse(readFileSync(metadataFile, 'utf8'));
  if (!/^\d+\.\d+\.\d+-experimental\.\d+$/.test(metadata.version)) {
    metadata.version = '1.2.0-experimental.3';
    writeFileSync(metadataFile, JSON.stringify(metadata));
  }
  const cacheDirectory = join(nodeHome, '.cache/seed4j-cli');
  mkdirSync(cacheDirectory, { recursive: true });
  const fixture = {
    seed4j,
    environment,
    javaDiagnostic: `Picked up JAVA_TOOL_OPTIONS: ${javaOptions}\n`,
    localProject,
    cacheFile: join(cacheDirectory, 'update-notifications.json'),
    version: metadata.version,
    targets,
    nodeDestinations,
    skillManifest,
  };

  for (const target of targets) {
    changeSkill(target.destination);
    verifyRefresh(fixture, target, [target]);
  }

  const [standardProject, , claudeProject] = targets;
  changeSkill(standardProject.destination);
  changeSkill(claudeProject.destination);
  verifyRefresh(fixture, claudeProject, [standardProject, claudeProject]);
  verifyRefresh(fixture, standardProject, [standardProject]);

  if (process.platform === 'linux' || process.platform === 'darwin') {
    const claudeSkills = join(localProject, '.claude/skills');
    rmSync(claudeSkills, { recursive: true });
    symlinkSync(join(localProject, '.agents/skills'), claudeSkills, 'dir');
    changeSkill(standardProject.destination);
    verifyRefresh(fixture, claudeProject, [standardProject, claudeProject], [standardProject, claudeProject]);
    assert.ok(lstatSync(claudeSkills).isSymbolicLink());
  }
} finally {
  if (tarballPath) {
    rmSync(tarballPath, { force: true });
  }
  rmSync(temporaryRoot, { force: true, recursive: true });
}

function verifyRefresh(fixture, selected, differences, refreshedTargets = [selected]) {
  const observed = [...fixture.targets.map(target => target.destination), ...fixture.nodeDestinations];
  const before = observed.map(skillTree);

  const notices = checkNotices(fixture);
  assert.equal(notices, differences.map(refreshNotice).join(''));
  assert.deepEqual(observed.map(skillTree), before);

  const selectedNotice = notices.split('\n')[differences.indexOf(selected)];
  const [, command] = selectedNotice.match(/ After this work, run (.+) to refresh it\.$/);
  const refreshed = runSkillCommand(fixture.seed4j, command, fixture.localProject, fixture.environment);

  assert.equal(refreshed.stdout, `Updated Seed4J CLI skill at ${selected.destination}.${EOL}`);
  assert.equal(noticeOutput(refreshed, fixture.javaDiagnostic), '');
  const expected = observed.map((destination, index) =>
    refreshedTargets.some(target => target.destination === destination) ? fixture.skillManifest : before[index],
  );
  assert.deepEqual(observed.map(skillTree), expected);
  assert.equal(
    checkNotices(fixture),
    differences
      .filter(target => !refreshedTargets.includes(target))
      .map(refreshNotice)
      .join(''),
  );
  assert.deepEqual(observed.map(skillTree), expected);
}

function checkNotices({ cacheFile, version, seed4j, localProject, environment, javaDiagnostic }) {
  writeFileSync(cacheFile, JSON.stringify({ registry: { version, checkedAt: Date.now() } }));
  const result = run(seed4j, ['--version'], localProject, environment);
  return noticeOutput(result, javaDiagnostic);
}

function noticeOutput(result, javaDiagnostic) {
  return result.stderr.replace(/\r\n/g, '\n').replaceAll(javaDiagnostic, '');
}

function refreshNotice({ destination, command }) {
  return `Seed4J CLI skill at ${destination} differs from the bundled skill. After this work, run ${command} to refresh it.\n`;
}

function changeSkill(destination) {
  writeFileSync(join(destination, 'SKILL.md'), 'Modified installed skill\n');
  writeFileSync(join(destination, 'references/stale.md'), 'Stale reference\n');
}

function runSkillCommand(seed4j, command, cwd, environment) {
  const [binary, ...args] = command.split(' ');
  assert.equal(binary, 'seed4j');
  return run(seed4j, args, cwd, environment);
}

function assertCanonicalSkill(destination) {
  assert.match(readFileSync(join(destination, 'SKILL.md'), 'utf8'), /^---\nname: seed4j-cli\ndescription: Use Seed4J CLI/);
  assert.match(readFileSync(join(destination, 'SKILL.md'), 'utf8'), /finish the current task normally/);
  assert.match(readFileSync(join(destination, 'SKILL.md'), 'utf8'), /Relay the notice and its/);
  assert.match(readFileSync(join(destination, 'references/applying-modules.md'), 'utf8'), /seed4j apply <module> --plan/);
  assert.match(readFileSync(join(destination, 'references/module-set-planning.md'), 'utf8'), /seed4j apply-set <modules\.\.\.> --plan/);
}

function skillTree(destination) {
  assert.ok(lstatSync(destination).isDirectory(), `Expected a regular directory at ${destination}`);
  const directories = [];
  const files = {};
  for (const entry of readdirSync(destination, { recursive: true, withFileTypes: true })) {
    const absolutePath = join(entry.parentPath, entry.name);
    const path = relative(destination, absolutePath).split(sep).join('/');
    if (entry.isDirectory()) {
      directories.push(path);
    } else {
      assert.ok(entry.isFile(), `Expected a regular file at ${absolutePath}`);
      files[path] = createHash('sha256').update(readFileSync(absolutePath)).digest('hex');
    }
  }
  return { directories: directories.sort(), files };
}

function run(command, args, cwd, env = process.env) {
  const result = spawnSync(command, args, { cwd, encoding: 'utf8', env });
  assert.equal(result.status, 0, result.error?.message ?? result.stderr);
  return result;
}
