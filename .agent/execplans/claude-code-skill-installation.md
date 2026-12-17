# Install and refresh the Seed4J CLI skill for Claude Code

## Purpose and success

Claude Code users can run `seed4j skill install --claude` in a project or add `--global` for user scope. A fresh Claude Code session
can discover `/seed4j-cli` and use the same bundled instructions and references available through the standard installation. A user
who receives a skill notice from the experimental npm launcher can run the suggested command to refresh exactly the reported
installation. Installation and the automated tests work without Claude Code or agent credentials.

The approved [Claude Code installation specification](../specifications/claude-code-skill-installation.md) is the authority for this
change. It addresses the discovery gap in [Seed4J #15341](https://github.com/seed4j/seed4j/issues/15341). Its destination table,
the [original install contract](../specifications/installable-agent-skill.md), and the
[notice contract](../specifications/experimental-update-notification.md) establish the expected results below.

## Context and limits

Work from the root `/home/renanfranca/projects/seed4j-cli`. Read [AGENTS.md](../../AGENTS.md) and the approved specification before
editing. Use Java 25 and Node.js 22 or newer. Follow the repository's hexagonal architecture, its observable behavior testing rules,
and the validation and Habit Hooks policy. The execution session owns branch creation, implementation, commit, and push.

At planning time, the local `main` contains the approved specification in `094bf7f`, on top of `e0de02a`. The live upstream `main`
was `67d8713c`, 14 commits ahead of `e0de02a`. After the handoff's initial status check and branch creation, check out no other branch.
On the new, unpublished implementation branch use `git fetch upstream main`, then inspect `git log --oneline upstream/main..HEAD`.
When the approved specification is the only local commit relative to `upstream/main`, run `git rebase upstream/main` on the new branch.
This carries the specification forward and leaves local `main` alone. Verify `git merge-base --is-ancestor upstream/main HEAD`, confirm
the specification is still present, and confirm the untracked ExecPlan is the only worktree change. Stop on an unexpected history or
rebase conflict and report the actual state. The planning session intentionally left the local commit on `main` and made no push.

Use `e0de02a` as the observed historical baseline for command behavior and `433dcd5` as the revision that established notice delivery
through the launcher. Inspect those revisions and recheck the affected files on the refreshed branch. The original installer has a
single `.agents/skills/seed4j-cli` path and an explicit local or global scope. The launcher currently maps two existing `.agents`
destinations to two refresh commands. This change adds one destination convention to each scope and carries forward their status,
ownership, staging, recovery, no-follow inspection, and notice suppression guarantees.

`--claude` selects the standard Claude Code directory, whether or not Claude Code is present or running. Default command invocations
continue to select `.agents/skills`. Separate installs can coexist and are maintained independently. The one skill source remains
`src/main/resources/skills/seed4j-cli/` in the JAR. The roadmap's additional skills, agent detection, alternate Claude configuration
roots, links, plugin distribution, and deduplication across agent catalogs are outside this scope.

## Milestones

### 1. Select and publish one skill destination

Start with the public CLI behavior in `src/test/java/com/seed4j/cli/command/infrastructure/primary/AgentSkillInstallationCommandsTest.java`
and `AgentSkillInstallationCliIT.java` in the same package. Use the existing tests for `.agents` as regression evidence. Use the CLI
process test for filesystem and process outcomes that the command tests with an installer substitute cannot demonstrate. In
`src/test/java/com/seed4j/cli/command/infrastructure/secondary/`, extend `AgentSkillContentAndScopeTest.java` and
`AgentSkillUpdateAndRecoveryTest.java` where needed. Reuse their temp-directory fixtures and documented failure simulation. A new
test must prove a behavior that the current scenarios miss.

Teach `src/main/java/com/seed4j/cli/command/infrastructure/primary/SkillInstallCommand.java` to accept and describe `--claude` with
`--global`. Map the options to a typed installation request holding `AgentSkillInstallationScope` and a distinct discovery convention.
Keep path spellings and CLI switches outside the domain. Carry the request through `command/application/AgentSkillInstallApplicationService.java`
and `command/domain/AgentSkillInstaller.java`. In `command/infrastructure/secondary/`, extend `AgentSkillInstallationPathResolver.java`,
`CurrentAgentSkillInstallationPathResolver.java`, and `FileSystemAgentSkillInstaller.java` to resolve one destination and publish it
through the existing `AgentSkillPublication`. Keep `Seed4JCliHome` resolution and `BundledAgentSkillResources` as the existing sources.
Update affected test fixtures to call the production request shape.

Acceptance is grounded in the approved specification's installation and refresh table and the inherited publication contract.
Run the four forms using isolated, distinct working and home directories. In each case exit `0` and the single `Installed Seed4J CLI skill at <path>.`
line identify the exact absolute normalized destination. Assert the complete set of regular bundle files and verify absent alternative
destinations stay absent. Where other destinations are populated, record their contents and verify preservation along with sibling
skills, agent configuration, Git state, and project history. Verify help advertises both switches and the local default. Reinstall
over changed and extra files under `.claude/skills/seed4j-cli` and expect the `Updated` line and restored bundle bytes. Simulate a
recoverable publication failure against that selected target and expect exit `1`, a diagnostic naming the target, no success line,
the previous content restored, and the other installation preserved. The existing tests cover the common cleanup and symlink behavior.

Run `./mvnw test -Dtest='AgentSkill*Test'` and
`./mvnw --batch-mode -ntp -Dit.test=AgentSkillInstallationCliIT test-compile failsafe:integration-test failsafe:verify`.
Expect both commands to pass and record the process and filesystem assertions that exercise the cases above.

### 2. Report and verify refreshes by installed path

In `test/npm/experimental-notifications.test.js`, reuse the launcher fixture to pin each literal path and its exact recommended
command. In `bin/update-notifications.js`, extend the path-to-command mapping in `skillNotices` with local and global `.claude`
destinations. Use the existing content comparison, throttle keyed by inspected destination, and output path. The launcher owns these
advisory checks. Java remains responsible for actual installation. Preserve the launcher activation rules, registry behavior, and
the existing `SKILL.md` instruction to finish work and relay the exact notice to the user. There is no new skill manifest or content
variant.

Per the notice contract and approved destination table, use exact stderr assertions for the four path and command pairs. With the
project `.agents` install current and the project `.claude` install different, observe only `seed4j skill install --claude` for the Claude
path. Reverse their contents and observe only `seed4j skill install` for the `.agents` path. Repeat for global paths, requiring
`--global` in each command and `--claude` only for `.claude`. With both installs different, verify independent notices on a successful
command and the existing rolling 24-hour limit per path. Assert the first notice changes no on-disk skill bytes. Reuse existing
missing, identical, unreadable, symbolic link, and suppression tests to cover the common inspection path. Add cases for the new
destinations only where existing proof is insufficient. Expected commands and paths must be literals in the expectations or test data.

Extend `tests-ci/npm-packed-skill.js` to retain the existing offline `npm pack` and isolated prefix installation. Exercise the two
Claude Code forms both through `java -jar` against the assembled JAR and through the installed npm binary. Compare relative files
and hashes to the manifest derived from that JAR. Demonstrate the notice-to-refresh journey using the real installed package and Java
payload with experimental notice eligibility in an isolated fixture. If the built package has the development version, set test
version metadata only in the disposable installed package and use deterministic registry evidence. Keep npm release metadata in the
repository untouched. Execute the exact suggested command for each target and verify the selected tree against the bundled bytes
and the other trees against their snapshots. Check again with fresh notice throttle state, so a hidden repeat notice cannot make a
broken refresh pass. With two different trees, a single refresh leaves the second eligible to produce its own notice.

Run `node --test test/npm/experimental-notifications.test.js`, then `./mvnw --batch-mode -ntp -DskipTests package`,
`npm run package:prepare`, and `npm run test:npm-packed-skill`. Expect the package to preserve one bundle, the four refresh actions
to match the table, and the actual repaired files to match the bundle. Record the exact notice and content evidence for each scenario.

### 3. Reconcile the documentation and check discovery

Update `README.md` for optional install examples and explicit `--claude` selection. Update `documentation/Commands.md` with the four
commands, destinations, selected-entry replacement, and path-based notices. Update `documentation/experimental-channel.md` with the
per-destination refresh actions and existing advisory behavior. In `documentation/hexagonal-architecture.md`, describe how the
primary adapter hands typed scope and convention to the existing installation capability and link to the Claude Code specification.
Treat the prior install and notice specifications as the original increments and use the approved follow-up for their destination
extension. Users should be able to find each exact flag combination and its effects in the commands reference and launch help.

Verify the install help using `java -jar dist/seed4j-cli.jar skill install --help` after package preparation. Check discovery with the
actual Claude Code CLI in two fresh sessions using isolated configurations and no other `seed4j-cli` installation. In the first,
install `--claude` in a temporary project, start Claude Code in that project, and verify `/seed4j-cli` is listed. In the second, align the
installer's effective user home with the isolated Claude Code user's home, install `--claude --global`, then start Claude Code in a
different, unrelated directory and verify the same entry is listed. Record the Claude Code version and result for each, without
capturing authentication material. If an isolated authenticated session is unavailable, record the discovery check as unverified and
report the blocker. The filesystem check alone does not demonstrate discovery. Run `npm run prettier:check` and `git diff --check`.

## Progress

- [x] Verify the approved source and record the clean planning baseline. The specification is committed locally as `094bf7f`.
      `git status --porcelain --untracked-files=all` was empty before writing this plan, `git check-ignore` did not match the plan,
      and `git ls-remote --exit-code upstream refs/heads/main` returned `67d8713c2765a574c2795a2dad7df998e78d9713`.
- [x] Select one installation destination and demonstrate CLI and recovery behavior. The branch was rebased onto
      `67d8713`, with the approved specification now at `4984dd0`. The first process test failed because `--claude` was
      unknown, then passed after the typed request and destination resolver were updated. The focused Maven unit suite
      verified help and the inherited publication checks. In-process command and filesystem tests also exercise the
      Claude selection because the process tests run outside the Maven test JVM. Failsafe passed six
      `AgentSkillInstallationCliIT` cases. The four first installations assert exact status and destination, the full
      resource tree and bytes, and absent alternate entries. The refresh case asserts replacement of modified and stale
      files and preservation of the other three entries, sibling skill, Claude settings, project history, generated file,
      Git HEAD, and index. The process using the injected publication fault asserts exit 1, the exact target on stderr,
      no stdout, restoration of the previous files, preservation of the standard skill, and cleanup of transient entries.
- [x] Extend the launcher notices and demonstrate refresh against the real package. The two Claude Code notice cases
      first failed with empty stderr. The focused Node suite then passed all 50 tests, including exact notices for each
      path with the other convention current, both notices when both project entries differ, and the rolling limit.
      Maven packaging, `npm run package:prepare`, and `npm run test:npm-packed-skill` succeeded. The packed test checked
      one skill bundle and matching manifest hashes, both Claude Code destinations through `java -jar`, and all four
      destinations through the offline packed npm installation. For each row it asserted the exact path and refresh
      command on stderr, ran that command, compared all four trees, and checked the result with fresh notice state. When
      both project trees differed, refreshing the Claude Code entry left the standard entry eligible for its own notice.
- [x] Reconcile documentation and verify Claude Code discovery. The README, commands reference, experimental channel
      guide, and architecture guide cover the flag combinations and selected entry behavior. The packaged
      `java -jar dist/seed4j-cli.jar skill install --help` displayed the default `.agents/skills`, both switches, and
      how to combine them. Claude Code 2.1.345 reported `seed4j-cli` in `slash_commands` on successful initialization
      in both fresh sessions. For the project case, `ccprincipal` ran in the temporary project after local installation.
      For the user case, `claude` ran from an unrelated temporary directory after installation into the temporary home.
      The sessions used isolated Claude configuration with the existing login mounted read-only. The user case used
      the Claude Code binary directly because ccam rejected a real global skills directory in a profile configured to
      share it via symlink. A control session with neither installation did not list the entry.
- [x] Run final validation and record the results. On 2026-12-17 all nine commands below exited 0. `./mvnw test`
      passed 537 tests, Failsafe passed all six skill process cases, and `npm run test:npm-package` passed 60 tests.
      Jar assembly, npm preparation, and the packed skill checks all passed. Prettier and `git diff --check` passed.
      Habit Hooks reported no automated findings. The unit JaCoCo report recorded zero missed lines and branches in
      `SkillInstallCommand` and `CurrentAgentSkillInstallationPathResolver`. The complete `clean verify` gate is covered
      by the PR workflow.

      The acceptance audit checked the literal expected paths and flags against the specification table. A dropped
      flag, install at more than one destination, or stale file fails the process assertions. A swapped notice command
      fails the exact stderr comparison. Comparing the other trees after refresh catches accidental replacement, and
      recreating the registry cache without throttle entries ensures a lingering difference produces a new notice.

## Validation

Run these final checks from the implementation branch after the milestones. Final results are recorded in Progress.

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

Resolve enforced Habit Hooks findings before completion and record the treatment of every finding. Follow `AGENTS.md` for the complete
`./mvnw clean verify` gate. CI runs that gate on the PR. Running it locally as an agent requires an explicit user request.

Before delivery, separately audit expectation correctness against the cited contracts and whether each test would fail on a plausible
incorrect result. Update Progress at milestone boundaries and immediately before the handoff back to the user. Record the command or
procedure, observed result, and test or artifact location for every acceptance scenario, including both discovery checks. Identify
failed checks or unverified criteria explicitly. Stop and report a failed final check or a blocked acceptance requirement before
committing or pushing. Keep release and synchronization operations in the repository's existing CI workflow for a future PR to `main`.
