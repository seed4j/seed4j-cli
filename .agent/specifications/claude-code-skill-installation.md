# Claude Code installation for the Seed4J CLI skill

## Status and sources

Approved specification for the Claude Code discovery gap reported in [Seed4J #15341](https://github.com/seed4j/seed4j/issues/15341).
The [scope discussion](https://github.com/seed4j/seed4j/issues/15341#issuecomment-7806270124) limits the change to the skill
that teaches agents to use Seed4J CLI. The terms **MUST** and **MUST NOT** are normative.

This specification extends the [installable agent skill contract](installable-agent-skill.md) from
[Seed4J CLI #321](https://github.com/seed4j/seed4j-cli/issues/321) and the
[experimental update notification contract](experimental-update-notification.md). The destination and refresh command table below
replace the corresponding destination lists in those contracts. Their remaining requirements continue to apply.

## Purpose and scope

Users MUST be able to install the existing `seed4j-cli` skill where a fresh Claude Code session can discover it, at project or user
scope. The skill continues to teach discovery, planning, module application, and verification through Seed4J CLI. Additional skills,
agent plugins, changes to `ai-context`, and cross-agent discovery or deduplication guarantees are outside this change.

Seed4J CLI MUST ship one canonical skill tree in its JAR. Every installation publishes the complete bundled tree as regular files
and directories, including `SKILL.md` and its references. The npm package uses the same JAR and skill manifest. Separate invocations
can install the same bundle in multiple destinations. Installations in distinct physical directories are refreshed independently.
Installation MUST work offline without Claude Code installed, agent configuration changes, or symbolic link creation.

## Installation and refresh command

```text
seed4j skill install [--claude] [--global]
```

| Install or refresh command               | Selected destination                                    |
| ---------------------------------------- | ------------------------------------------------------- |
| `seed4j skill install`                   | `<current-working-directory>/.agents/skills/seed4j-cli` |
| `seed4j skill install --global`          | `<user-home>/.agents/skills/seed4j-cli`                 |
| `seed4j skill install --claude`          | `<current-working-directory>/.claude/skills/seed4j-cli` |
| `seed4j skill install --claude --global` | `<user-home>/.claude/skills/seed4j-cli`                 |

`--claude` chooses the standard Claude Code skills directory. `--global` chooses user scope independently of the skills directory.
Help MUST describe both options, their combination, and the local `.agents/skills` default. Project scope uses the exact process
working directory. User scope uses the CLI home derived from `user.home`. The command MUST select its destination solely from the
options and scope base. Alternate Claude Code configuration directories are outside this contract.

Each invocation MUST operate on exactly one selected `seed4j-cli` entry. It MUST create missing parent directories in that target
and preserve sibling skills, physically separate installations, and existing agent configuration. First installation and replacement
MUST retain the existing `Installed` and `Updated` messages on `stdout` with the selected absolute, lexically normalized path. The existing
exit codes and `stderr` failure behavior apply to both directory conventions.

Symbolic links in the parent paths MUST be supported, including when `.agents/skills` and `.claude/skills` lead to the
same physical directory or to a common directory that has yet to be created. Installing or refreshing through either path
MUST publish the shared skill visible through both paths. An invalid unselected parent path MUST NOT prevent installation
at the selected destination. Failures at the selected path retain the existing failure and recovery behavior.

The existing ownership and recoverable publication rules apply to the selected entry in either convention. Explicit installation
replaces the entire selected `seed4j-cli` entry, including manual modifications and stale files. An entry that is a symbolic link
is replaced without following its target. A failed replacement MUST follow the existing staging, restoration, and cleanup
guarantees. Installing or refreshing a skill MUST leave Seed4J project history, generated project files, and Git state untouched.

## Experimental update notices

The experimental npm launcher MUST use the four destinations in the table and the existing full-tree comparison against the bundle
in the active package. An eligible notice MUST identify the differing destination and give the command from the same row of the table.
Destination selection for the notice MUST depend on the path inspected. A caller's agent, process ancestry, and agent-specific
environment signals MUST NOT affect the recommended command.

For global checks, `<user-home>` MUST use the JVM's `user.home`, matching the corresponding `--global` invocations when
the CLI home is derived from that property. Spring-only home overrides are outside this guarantee. If the launcher cannot
establish the JVM home, it MUST skip the global skill checks while continuing to evaluate project skills and npm releases.
The notification cache MUST remain under the home returned by Node's `os.homedir()`.

The launcher MUST evaluate each installed destination independently. Missing destinations and identical installations produce no
skill notice. If installations in the same scope both differ, the launcher MUST report each eligible destination separately, subject
to the existing once per rolling 24-hour period limit per destination. This includes paths to a shared physical directory.
Refreshing either shared path MUST make the bundled content visible through both, so subsequent eligible checks report no
difference for either. An unreadable destination MUST retain the existing advisory failure behavior.
The existing read-only inspection and symbolic link protections apply to the additional locations. The launcher
MUST leave every skill installation untouched.

The existing notification eligibility, npm release notice, and output behavior apply. The bundled skill MUST continue to direct the
agent to finish the current task and then relay the notice and exact refresh command for the user's decision. In particular, an agent
that relays a refresh command for a Claude Code destination MUST preserve `--claude` and preserve `--global` when present.

## Responsibility and documentation

The primary adapter owns CLI option spelling, help, and presentation. Application and domain code use explicit types for installation
scope and destination selection. Secondary infrastructure resolves paths, reads the bundled skill resources, and publishes the
selected tree. The experimental npm launcher owns advisory comparison and renders the refresh action for the affected path.

The implementation MUST update CLI help, the README, the commands reference, and the experimental channel documentation with the
relevant installation and refresh behavior. Documentation MUST explain that the `--claude` form installs only into the selected
Claude Code directory, that physically separate installations are refreshed independently, that shared parent paths expose the same
updated skill, and that explicit refresh replaces manual changes within the selected skill entry. The CLI implementation targets a PR
to `main` and uses the existing checked synchronization and release flow to reach the experimental channel.
See [repository workflows](../../documentation/workflows.md#synchronize-stable-changes-into-experimental).

## Acceptance and evidence

- **Destination selection.** Exercise all four invocations through the CLI with isolated working and user directories. Verify the
  complete bundled tree, exact success status and destination, and preservation of physically separate destinations and sibling skills.
  With physically separate parent directories, a fresh `--claude` installation MUST leave the corresponding `.agents/skills/seed4j-cli`
  entry absent. Include regression coverage for both invocations without `--claude`.
- **Shared and unselected parent paths.** Exercise all four invocations with linked parent paths leading to one physical skill tree
  containing modified and stale files. Verify the exact selected-path success message, bundled tree through both aliases, preserved
  parent link and sibling skill, and removal of the stale file. Verify first installation into a shared parent that does not yet exist,
  and successful standard installation with a regular file or dangling symbolic link at the unselected Claude Code parent path.
- **Replacement and recovery.** Exercise an existing Claude Code installation with modified and stale files. Verify that the selected
  tree matches the bundle after refresh and the physically separate tree's bytes are preserved. Verify that a recoverable publication
  failure preserves the previous installation and reports failure for the selected destination.
- **Packaged distribution.** Verify the local and global Claude Code paths through the packaged JAR and real packed npm launcher.
  Confirm that the installed tree matches the single bundled skill and that installation requires no download.
- **Notice and refresh.** Use isolated destinations with one current and one differing installation. Cover a difference under each
  directory convention and each scope. The launcher MUST display the affected path and exact refresh command. Execute the
  recommended command and compare the resulting files with the bundled tree, verifying that the physically separate installation's
  bytes are preserved. A subsequent notice check with independent throttle state MUST report no difference for the refreshed installation.
  Verify that when both physically separate installations differ, one command refreshes its own destination and the other remains
  eligible for its own notice. With a shared project skill, verify both path-based notices, execute one suggested command through the packed launcher,
  compare both aliases with the bundle, and verify neither path produces a subsequent notice after resetting the throttle.
  Exercise the inherited notice suppression, Java-home selection, and output behavior through the npm launcher tests.
- **Claude Code discovery.** In fresh Claude Code sessions using isolated configuration, verify that `/seed4j-cli` is available after
  a project installation from that project and after a user installation from an unrelated working directory. Use a setup with no
  other `seed4j-cli` installations so the observed skill can be attributed to the selected scope. Filesystem and launcher tests MUST
  run independently of Claude Code and credentials.

Claude Code documents the [standard project and personal skill locations](https://code.claude.com/docs/en/skills#choose-where-skills-load).
