# Preserve independent Seed4J skill destinations

## Purpose and success

An install or refresh must preserve the other convention's installation. If the selected `.claude/skills` and `.agents/skills`
directories in the same scope lead to the same physical location, the command must explain the collision before writing anything.
A link to a separate directory, such as a shared directory managed by ccam, remains usable.

An experimental npm notice for a global skill must name the location the recommended refresh command will actually use. When the
Node home and Java `user.home` differ, the experimental launcher must inspect the Java home for both global skill conventions.
Executing the suggested command must replace the advertised tree. The change addresses the two findings against the approved
[Claude Code installation specification](../specifications/claude-code-skill-installation.md) and its
[completed implementation plan](claude-code-skill-installation.md).

## Context and limits

Repository root is `/home/renanfranca/projects/seed4j-cli`. Read [AGENTS.md](../../AGENTS.md), use Java 25 and Node.js 22 or newer, and
follow the repository's validation policy. This is follow-up work on `feat/15341-claude-code-skill-installation`, based on
`f46a62f` (`feat(command): install bundled skill for Claude Code`). The local and `origin` feature branch both pointed to that commit
when planning started. Reuse that feature branch through the `create-git-branch` skill's same-task rule. Verify the branch and
remote tip before implementation. If the branch has moved, inspect the new changes before proceeding. Keep `main` and `experimental`
outside the implementation worktree and use an ordinary push to the existing feature branch after validation.

The historical contract is the [original installer specification](../specifications/installable-agent-skill.md) and the
[experimental notification specification](../specifications/experimental-update-notification.md), as extended by the Claude Code
specification in `4984dd0`. At `f46a62f`, `CurrentAgentSkillInstallationPathResolver` returns a lexically normalized path and
`AgentSkillPublication` creates and moves entries under its parent. A symbolic link in that parent path can therefore redirect the
publication. `bin/update-notifications.js` currently uses `os.homedir()` both for the cache and for global skill inspection, while
`Seed4JCliHomeConfiguration` supplies the installer with the CLI home derived from Java `user.home`. The feature added the same
home mismatch to Claude Code that already existed for the standard convention.

Keep the existing four install commands, single offline bundle, status messages on success, selected-entry replacement and recovery,
and per-path notice behavior. Agent configuration discovery, changes to ccam, alternate Claude Code configuration roots, and migrating
the npm notice cache are outside scope. Use isolated test directories for all linked-path and home override scenarios.

## Decisions

**Detect a collision between the two conventions at the selected scope.** Compare the directories where the installer would
publish `seed4j-cli`, before creating either parent or moving anything. Refuse a collision with exit `1`, no success output,
and an actionable `stderr` diagnostic that identifies both paths and explains that independent installations need distinct skill
directories. A blanket prohibition on symbolic links would also reject separate ccam-style storage. Following or rewriting the
selected skill entry itself during this check would change the existing replacement contract, so the collision check concerns its
parent directories. Preserve diagnostic and success paths in their existing absolute, lexically normalized form.

**Use the Java home for global skill checks and keep the Node home for the existing cache.** Obtain Java's effective `user.home`
through the existing launcher JVM probe under the same Java executable and environment as the JAR. The preferred probe is
`java -XshowSettings:properties --version`, with the settings option before `--version`. Consume the home property privately and
leave the version gate and Java command forwarding behavior intact. Parsing `JAVA_TOOL_OPTIONS` in Node would duplicate Java's option
precedence. Forcing `-Duser.home` to the Node home would move the CLI's configuration and installation locations. If the Java home
cannot be established, omit global skill checks for that invocation while allowing project and npm release notices to run. Accept
an absolute home reported by the JVM, since a relative property alone does not establish Java's destination. Keep probe output
private, including any unrelated JVM properties. Check the selected source against the packaged CLI before accepting it as
authoritative for the supported `user.home` contract.

## Milestones

### 1. Reject colliding installation directories before publication

Start with a failing CLI scenario in
`src/test/java/com/seed4j/cli/command/infrastructure/primary/AgentSkillInstallationCliIT.java`. Create independent temp bases for the
project and Java home, then seed `.agents/skills/seed4j-cli` with identifiable content and an extra file. In each selected scope create
`.claude/skills` as a link to `.agents/skills`. Invoke the standard and Claude Code forms for that scope. Expect exit `1`, empty stdout,
a diagnostic containing the two absolute paths, and byte-for-byte preservation of the tree. Verify neither link nor its target is
replaced and no staging or backup directories appear. Cover first installation when the existing discovery parents lead to the same
location but their common `skills` directory does not yet exist. That command must fail before creating it. Use the existing CLI
process harness for representative exit and diagnostic assertions, and `AgentSkillContentAndScopeTest.java` in the secondary test
package for remaining path cases if this avoids duplicate process coverage.

Add a positive case for a linked `.claude/skills` directory targeting a separate, existing shared directory in the temp area. The
Claude Code command must succeed, write the complete bundle in the shared directory, and preserve the `.agents` tree and link. Reuse
the pre-existing test which replaces a link at the `seed4j-cli` entry itself without following its target. Keep ordinary first
installation with missing, distinct directories covered by the existing four-destination tests. Any platform limitation on test
fixtures that need real links must be explicit. The Linux suite must exercise them.

Keep the check in the secondary adapter, beginning with
`src/main/java/com/seed4j/cli/command/infrastructure/secondary/CurrentAgentSkillInstallationPathResolver.java`. Resolve the physical
locations of both `skills` parents before `FileSystemAgentSkillInstaller` invokes `AgentSkillPublication`. Compare filesystem identity
for existing parents. For a missing parent, resolve the nearest existing ancestor and carry forward the missing segments, so the
comparison also works before first creation. Distinguish missing paths from inspection failures. A directory collision or an inspection
failure that prevents establishing the destination must surface through the existing `AgentSkillInstallationException` path.
Reuse existing path and failure conventions. Keep the staging and recovery machinery responsible for publication itself.

Run `./mvnw test -Dtest='AgentSkill*Test'` and
`./mvnw --batch-mode -ntp -Dit.test=AgentSkillInstallationCliIT test-compile failsafe:integration-test failsafe:verify`. Expect the
new collision cases to fail against `f46a62f` and pass after the fix, with the ordinary, linked-but-distinct, and recovery cases green.

### 2. Resolve global notices against the Java home

In `test/npm/experimental-notifications.test.js`, arrange that the fake launcher JVM reports a Java home distinct from the Node home.
Seed changed `.agents` and `.claude` trees under the Java home. Place different files under the same conventions in the Node home,
so looking there would produce a plausible but wrong notice. Assert exact stderr path and command pairs for `--global` and
`--claude --global` and preservation of both homes. Cover missing Java home evidence with a stale Node-home skill, a changed project
skill, and a cached eligible release notice. The last two notices must still appear and stdout and the exit code must be preserved.
Use `test/npm/seed4j-command.test.js` for the existing launcher version, argument, signal, and stream guarantees. Update the fake JVM
probe as needed. Validate the observed behavior rather than merely asserting probe arguments.

Adjust `bin/seed4j.js` to obtain `user.home` from the captured JVM settings and pass it to `startNotifications`. Adjust
`bin/update-notifications.js` to derive both global destinations from that home. Preserve the cache rooted in `os.homedir()`, the
existing registry worker, the read-only comparison, notice throttling, and suppression during installation, failed commands, and
shell completion. Reuse the JVM process already needed for the version check instead of starting an additional probe process.
Handle spaces and `=` inside a path and avoid forwarding arbitrary property output. A missing or unusable home must leave global
notices silent for that invocation and leave the project checks operational.

In `tests-ci/npm-packed-skill.js`, extend the installed package fixture to make its `HOME` and `USERPROFILE` differ from Java
`user.home` set through `JAVA_TOOL_OPTIONS`. Keep the existing cache in the Node home. Exercise both global refresh forms against
the real JAR inside the real packed npm launcher. For each form, verify that the notice names the Java tree, execute exactly its
suggested command, compare the resulting tree hashes with the packaged manifest, and verify the Node-home trees are untouched.
Run a second notice check with independent throttle state and confirm the refreshed Java path is no longer reported. The fixture
can use a temporary home containing spaces to validate the real JVM property format without relying on local machine settings.

Run `node --test test/npm/seed4j-command.test.js test/npm/experimental-notifications.test.js`,
`./mvnw --batch-mode -ntp -DskipTests package`, `npm run package:prepare`, and `npm run test:npm-packed-skill`. Expect normal Java
streams and exit codes, both exact global refresh journeys, and successful regression checks for the other destinations.

### 3. Reconcile the public contract

In `documentation/Commands.md` and `.agent/specifications/claude-code-skill-installation.md`, explain that linked parents are
supported when their destinations are physically distinct and that the common-directory case is rejected before publication. In
`documentation/experimental-channel.md`, state that global skill notices use the same CLI home as `--global` while the launcher cache
keeps its existing location. Preserve the exact command and destination tables. Run `npm run prettier:check` and `git diff --check`.
The original Claude Code discovery smoke test remains evidence for distinct standard installations. For these fixes use the CLI,
filesystem, and real npm package as the acceptance boundaries. No agent login or user configuration change is needed.

## Progress

- [x] Verify the starting state and inspect the two findings. Before this plan, the worktree was clean and the feature branch was at
      `f46a62f`. The review reproduced an unexpected successful overwrite through colliding destination directories in local and
      global scope. It also observed `--claude --global` install under the JVM home while the notice still pointed to the stale Node
      home. In planning, the real Java 25 probe reported `user.home` with spaces and `=` when the settings option preceded `--version`.
- [x] Prove and fix collision handling for both conventions in the selected scope, including separate shared storage. Reused the
      attached feature branch after both `git rev-parse HEAD '@{upstream}'` and `git ls-remote` confirmed `f46a62f`. The Failsafe
      command in Validation exited `1` before the fixes because all four refreshes and, in a separate run, the first install
      returned `0`. After the fixes it exited `0` with 12 cases and no skips. `AgentSkillInstallationCliIT` checks exact CLI status,
      preserved file bytes and directory entries, unchanged links, and the complete bundle in distinct shared storage.
      `./mvnw test -Dtest='AgentSkill*Test'` exited `0` with 26 cases, including the existing selected-entry link replacement and
      `AgentSkillContentAndScopeTest` coverage for an invalid file and a dangling link. The invalid file scenario reproduced a
      successful write before directory validation was added. New real-link fixtures run on Linux and macOS.
- [x] Align both global notices and verify that their exact commands refresh the advertised paths. The focused `node --test`
      command in milestone 2 exited `1` on the old launcher because both notices named the Node paths. With the Java home in use,
      the absence and unusable-home scenarios also exposed an incorrect fallback to the Node paths. After removing that fallback,
      the suite exited `0` with 62 tests. `experimental-notifications.test.js` checks the exact path and command for both global
      conventions, the original bytes in both homes, private probe output, and the project and release notices when global
      checks are skipped. `./mvnw --batch-mode -ntp -DskipTests package` and `npm run package:prepare` exited `0`.
      `npm run test:npm-packed-skill` exited `1` before the launcher change because it reported the unrelated Node-home trees.
      It now exits `0`. `verifyRefresh` in `tests-ci/npm-packed-skill.js` runs the command extracted from each notice using the
      real launcher and JAR, compares the selected tree with the packaged manifest, checks the other trees' hashes, and resets
      the notice cache before confirming the refreshed path stays silent. The Java home contains spaces and `=` in both fixtures.
- [x] Reconcile documentation and record final acceptance and validation evidence. The commands reference and Claude Code
      specification describe physically distinct parent directories and rejection before publication. The experimental channel guide
      distinguishes the CLI home used for global checks from the existing Node cache location. The command and destination tables
      retain all four pairs. All nine commands below exited `0` using Java 25 and Node.js 24. `./mvnw test` passed 539 tests,
      Failsafe passed all 12 skill CLI scenarios, and `npm run test:npm-package` passed 63 tests. The packed skill run used the
      freshly built JAR and npm manifest. Prettier and `git diff --check` passed, and Habit Hooks reported no findings.

## Validation

The following checks are planned. Run them from the implementation branch after the milestones.

```bash
./mvnw test
./mvnw --batch-mode -ntp -Dit.test=AgentSkillInstallationCliIT test-compile failsafe:integration-test failsafe:verify
npm run test:npm-package
./mvnw --batch-mode -ntp -DskipTests package
npm run package:prepare
npm run test:npm-packed-skill
npm run prettier:check
habit-hooks
git diff --check
```

Analyze every Habit Hooks result and resolve enforced findings. Follow `AGENTS.md` for the complete Maven gate. The PR workflow runs
`./mvnw clean verify`; agent execution of that full gate locally requires an explicit user request. Run the planned validations and stop
before committing or pushing if a required check fails or acceptance is blocked.

Before delivery, confirm each expectation against the cited contracts and separately confirm that its evidence would fail against the
incorrect behavior reproduced on `f46a62f`. In Progress, record the actual command, exit or result, and assertion location for each
case. Include both preservation evidence and the follow-up notice after a real refresh. Identify any failed check or unverified case.
Use the existing branch and CI workflows for this follow-up; keep the completed original ExecPlan as historical evidence.
