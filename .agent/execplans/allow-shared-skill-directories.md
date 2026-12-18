# Respect user-configured shared skill directories

## Purpose and success

Seed4J CLI users may configure `.agents/skills` and `.claude/skills` as separate directories or make both paths lead to a common
directory through symbolic links. Installation and refresh must succeed through the selected convention in either arrangement.
When both paths lead to one physical `seed4j-cli` directory, refreshing it through either convention naturally makes the same
updated files visible through both paths. The existing Java-home correction for global skill notices remains part of this feature.

This plan supersedes the directory collision decision in the [previous follow-up plan](skill-destination-consistency.md) following
the user's review discussion. The [Claude Code installation specification](../specifications/claude-code-skill-installation.md)
must be reconciled with that revised decision during implementation. The originating requirement remains
[Seed4J #15341](https://github.com/seed4j/seed4j/issues/15341).

## Context and limits

Repository root is `/home/renanfranca/projects/seed4j-cli`. Read [AGENTS.md](../../AGENTS.md) and use Java 25 and Node.js 22 or newer.
This is follow-up work on `feat/15341-claude-code-skill-installation`. Reuse the feature branch through the `create-git-branch`
skill's same-task rule. The attached branch and its `origin` counterpart pointed to `1d4e781` (`fix(command): preserve independent
skill destinations`) at planning time. Check the branch and remote tip before implementation. Inspect intervening changes if either
tip moved. Commit and push normally to the existing branch after validation.

At `f46a62f`, `CurrentAgentSkillInstallationPathResolver` simply selected one absolute, lexically normalized destination.
At `1d4e781`, it additionally resolved both physical parent directories and raised errors when they were shared or when the other
parent was invalid. The user has explicitly reconsidered that requirement and wants the CLI to respect their directory arrangement.
Restore the earlier destination-selection behavior while retaining the remainder of the Claude Code feature.

The [original installer contract](../specifications/installable-agent-skill.md) governs replacement of the selected skill, cleanup
and recovery, including the no-follow rule when the `seed4j-cli` entry itself is a symbolic link. The revised decision concerns links
in the parent directories. All four installation forms, existing bundle contents, status messages and exit codes continue to apply.

The launcher in `bin/seed4j.js` already obtains the absolute JVM `user.home` through the version probe and `bin/update-notifications.js`
uses it for both global skill paths. It keeps the cache under Node's `os.homedir()`. The user accepts this implementation. Overrides
introduced only through Spring application configuration, such as `SPRING_APPLICATION_JSON`, are outside the global-notice
compatibility guarantee. Agent-specific settings and ccam integration remain outside scope. Keep this change limited to simplifying
the installer, updating the affected tests, and reconciling documentation.

## Decisions

- **Support shared physical directories.** The chosen CLI flags select a path, and the user's filesystem configuration determines
  where that path leads. Independent updates apply to physically distinct installations. Both aliases expose the same content when
  deliberately shared. The rejected collision guard introduced extra restrictions and complexity without being needed for this
  behavior. Let the existing publication flow handle failures on the selected path.
- **Keep notices path-based and the JVM home authoritative for global checks.** Both aliases may produce their ordinary notices when
  the shared skill differs. Following either suggested refresh command updates the shared files, and the next eligible notice check
  observes the bundled content through both paths. Keep the existing global notice code and cache location. Extending detection to
  Spring-only overrides would expand the implementation beyond the supported Java-home contract.

## Milestones

### 1. Remove the collision restriction

Start with behavior changes in
`src/test/java/com/seed4j/cli/command/infrastructure/primary/AgentSkillInstallationCliIT.java`. Rework the four parameterized
collision-rejection cases into successful refresh cases for the existing shared tree, covering both conventions in project and user
scope. Start with modified `SKILL.md` and a stale file, then run the existing installation command for the selected row. Observe exit
`0`, `Updated Seed4J CLI skill at <selected-absolute-path>.`, empty stderr, the complete bundled tree through both aliases, unchanged
parent link, and the stale file removed under the selected physical tree. Verify a sibling skill outside that tree is preserved.
Convert the existing shared-but-missing `skills` directory scenario into a successful first installation, expecting `Installed` and
the complete bundle visible from both paths. Reuse the positive separate-shared-storage case and ordinary four-destination tests.
The existing Linux/macOS link fixtures suffice; cover real symbolic links on Linux.

In `src/test/java/com/seed4j/cli/command/infrastructure/secondary/AgentSkillContentAndScopeTest.java`, change the two tests that require
failure solely because the unselected convention has a regular file or a dangling link. The standard command succeeds with a complete
bundle at its selected path and the unselected file or link remains intact. Preserve the existing selected-path failure and recovery
tests in `AgentSkillUpdateAndRecoveryTest.java` and `AgentSkillPublicationFailureRecoveryTest.java`.

Run the focused tests for the new expectations and capture the failure on `1d4e781`. Then simplify
`src/main/java/com/seed4j/cli/command/infrastructure/secondary/CurrentAgentSkillInstallationPathResolver.java` to the destination
selection used at `f46a62f`. Remove the now-unused collision inspection methods, record, imports, and diagnostics. Reuse the existing
scope/convention mapping, `FileSystemAgentSkillInstaller`, and `AgentSkillPublication`. Those components already publish and recover
the chosen skill tree.

Run `./mvnw test -Dtest='AgentSkill*Test'` and
`./mvnw --batch-mode -ntp -Dit.test=AgentSkillInstallationCliIT test-compile failsafe:integration-test failsafe:verify`.
Expect the new shared-directory and unselected-path cases and the existing distinct-directory and recovery cases to pass.

### 2. Verify the real package and reconcile the contract

Keep `bin/seed4j.js`, `bin/update-notifications.js`, and `test/npm/experimental-notifications.test.js` as delivered at `1d4e781`.
Run their existing tests, including differing Java/Node homes, missing Java-home evidence, and the path-to-command mapping. In
`tests-ci/npm-packed-skill.js`, reuse the existing isolated npm package and notice helpers for a small shared-project-directory case
on a platform supporting the link fixture. After the existing distinct-path checks, create the shared arrangement in the temporary
project, make the one physical tree differ, and verify the existing notices identify the two paths. Execute one of the exact suggested
commands and assert that the real installed npm launcher returns success and both aliases match the packaged skill. After resetting
the throttle cache as the existing test does, neither alias should produce a notice. Retain the existing packed tests for both global
commands with a deliberately different Node home. Avoid new launcher logic or agent-dependent tests.

Update `README.md`, `documentation/Commands.md`, and `.agent/specifications/claude-code-skill-installation.md` so the independent
installation guarantee is explicitly about distinct physical directories. Remove the parent-collision rejection requirement and
the corresponding diagnostic. Explain that users who share a parent directory will see the same updated skill through both paths,
and a symbolic link at the selected `seed4j-cli` entry retains the original ownership/replacement semantics. Update acceptance text
accordingly. In `documentation/experimental-channel.md`, describe the consequence of shared paths for notices and limit the Java-home
guarantee to JVM `user.home`. Reflect the same limit in the specification and keep the existing cache location. The original and
follow-up execution records remain historical evidence of their then-current decisions.

Run `npm run test:npm-package`, `./mvnw --batch-mode -ntp -DskipTests package`, `npm run package:prepare`,
`npm run test:npm-packed-skill`, `npm run prettier:check`, and `git diff --check`. Expect no regression in Java-home selection or the
four ordinary installation forms and a successful refresh of the shared tree. Audit the documentation for the superseded collision
rule and confirm the exact four commands and destinations are retained. No new Claude Code authentication or live configuration
changes are required for these filesystem and launcher scenarios.

## Progress

- [x] Confirm the starting revision and locate the restriction and notice handling. Before this plan the working tree was clean,
      the current feature branch and remote were both at `1d4e781`, and the proposed plan path was not ignored. Read the resolver
      at `f46a62f` and compare it with `1d4e781`. The previous review observed shared-parent refresh commands returning exit `1`
      even when the launcher recommended them. The user has chosen to allow shared directories and limit supported home selection
      to JVM `user.home`.
- [x] Restore path selection and verify both shared and distinct destination behaviors. Reconfirmed attached branch and actual
      remote tip at `1d4e781`; the sole untracked file was this plan. On Linux with Java 25 and Node 24, ran the changed tests
      before production edits. `./mvnw test -Dtest='AgentSkill*Test'` exited 1 with the expected two unselected-path errors
      (26 tests); `./mvnw --batch-mode -ntp -Dit.test=AgentSkillInstallationCliIT test-compile failsafe:integration-test failsafe:verify`
      exited 1 with five expected shared-directory failures (12 tests). Restored the resolver from `f46a62f` and reran both
      commands: exit 0, 26 and 12 tests respectively, zero failures, errors, or skips. Surefire and Failsafe reports under
      `target/` verify all four selected paths, shared refresh and first install, sibling and link preservation, stale removal,
      separate directories, unselected invalid paths and publication recovery.
- [x] Verify packed refresh and notification regressions, and reconcile the documentation. The packed test links the project
      `.claude/skills` to `.agents/skills`, modifies the shared tree, checks both exact notices, executes the suggested
      `seed4j skill install --claude`, compares both trees with the packaged manifest, and checks that neither path produces a notice
      after cache reset. The distinct-path cases and both global commands with different JVM and Node homes still pass. The
      README, commands reference, experimental channel documentation and Claude Code specification now describe the selected
      entry, shared parent paths, independent physical destinations, and JVM home limit. Audited the four exact command/destination
      pairs and inherited ownership, recovery, and notice contracts. No obsolete collision diagnostic remains in current sources or
      normative documentation; historical plans are retained.
- [x] Finish final validation and audit. Observed exit 0 for the initial final validation:
  - `./mvnw test` (539 tests, zero failures, errors, or skips; `target/surefire-reports`).
  - `./mvnw --batch-mode -ntp -Dit.test=AgentSkillInstallationCliIT test-compile failsafe:integration-test failsafe:verify`
    (12 tests, zero failures, errors, or skips; `target/failsafe-reports`).
  - `npm run test:npm-package` (63 passed, zero failures or skips, including JVM home and exact command notices).
  - `./mvnw --batch-mode -ntp -DskipTests package` (repackaged `target/seed4j-cli-0.0.0-SNAPSHOT.jar`).
  - `npm run package:prepare` (prepared `dist/seed4j-cli.jar` and skill manifest).
  - `npm run test:npm-packed-skill` (all assertions passed against the actual isolated npm installation in
    `tests-ci/npm-packed-skill.js`, including shared refresh and subsequent notice absence).
  - `npm run prettier:check` (all matched files formatted).
  - `habit-hooks` (automated checks passed, no findings; reviewed the diff and acceptance criteria).
  - `git diff --check` (no whitespace errors).
    The resolver is byte-identical to its version at `f46a62f`; the launcher, notification tests, and publication/recovery
    implementation are unchanged from `1d4e781`. Verified the revised specification and documentation against the approved
    scope and inherited contracts. The complete CI gate `./mvnw clean verify` and live Claude Code discovery were not rerun
    in this follow-up, as scoped in the plan.
  - After recording these results, a repeat of `npm run prettier:check` exited 1 because this plan's formatting needs
    correction. The chained `git diff --check` did not run. Stopped before commit and push per the user's explicit
    instruction to stop on a final validation failure.
  - During review follow-up on 2026-12-18, formatted this plan with Prettier and reran `npm run prettier:check` and
    `git diff --check`. Both exited 0. The user authorized publishing the implementation and then removing the three
    feature ExecPlans in a separate commit. Their contents will be available in the branch history.

## Validation

The following commands are planned final checks from the implementation branch.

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

Review all Habit Hooks findings and resolve enforced findings. CI runs `./mvnw clean verify`; follow `AGENTS.md` for authorization
to run that full gate locally. Before delivery, verify the revised expectations against the cited approved scope and historical
contracts separately from the tests' ability to demonstrate each expectation. In Progress record the observed command, exit status,
and assertion or artifact location. Include the actual shared-path refresh and its subsequent notice check, the separate-path
regressions, and any failed or unverified checks. Stop before committing and pushing if a required check fails or acceptance is
blocked. Reuse the current branch and the existing main-to-experimental workflow for subsequent delivery.
