# Release notes

## Seed4J 3.0 engine and module sources

Seed4J CLI runs on the Seed4J 3.0 engine and no longer ships the official modules: it reads them from module sources,
by default `com.seed4j:seed4j-core-modules` in the Seed4J engine version printed by `seed4j --version`, resolved from Maven
Central on first use. Declare extensions, or another version of the official modules, with `seed4j.sources` in
`~/.config/seed4j-cli/config.yml` (see [Module Sources](Commands.md#module-sources)).

- `seed4j list` shows the source of each module.
- `seed4j sources` lists the sources and the updates you can use.
- `seed4j history` shows the modules applied to a project and their properties.
- `seed4j --version` prints the Seed4J API version, which decides the sources the CLI can run.
- When the sources cannot be loaded, the module commands explain why and exit with code `1`, while `--version`,
  `--help` and `sources` keep working.

## Breaking change in the next release

Seed4J CLI now uses the Seed4J engine and the packaged core modules. Loading runtime extension JARs has been removed from
both channels. `seed4j --debug <command>` remains available and shows Spring Boot startup diagnostics: debug logs and the
auto-configuration report.

If `~/.config/seed4j-cli/config.yml` still contains `seed4j.runtime.mode: extension`, the launcher exits with code `1`
before Spring starts. Set `seed4j.runtime.mode: standard` in that file and run `seed4j list` again. The CLI leaves your
configuration, installed JAR, metadata and cache untouched.

`seed4j extension --help` describes the transition. The former `extension install`, `extension enable` and
`extension disable` invocations exit with code `2`. The stable channel continues to offer the `seed4j-extension`
generator, and extensions are declared as module sources (see [Use an extension](workflows.md#use-an-extension)).
