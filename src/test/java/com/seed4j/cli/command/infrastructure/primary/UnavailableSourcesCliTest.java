package com.seed4j.cli.command.infrastructure.primary;

import static org.assertj.core.api.Assertions.assertThat;

import com.seed4j.cli.Seed4JCliApp;
import com.seed4j.cli.SystemOutputCaptor;
import com.seed4j.cli.UnitTest;
import com.seed4j.cli.bootstrap.domain.Seed4JCliArguments;
import com.seed4j.cli.bootstrap.domain.Seed4JCliHome;
import com.seed4j.cli.bootstrap.infrastructure.secondary.SpringBootLocalCliRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@UnitTest
class UnavailableSourcesCliTest {

  private static final String DIAGNOSTIC_PREFIX = "Seed4J module sources unavailable: ";
  private static final String HINT = "Check seed4j.sources in ~/.config/seed4j-cli/config.yml, or run seed4j sources.";

  @TempDir
  private Path home;

  @Test
  void shouldReportUnavailableSourcesForAModuleCommand() throws IOException {
    configure(invalidCoordinate());

    Run result = run("list");

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.out()).isEmpty();
    assertThat(result.err()).startsWith(DIAGNOSTIC_PREFIX).contains(HINT);
  }

  @Test
  void shouldReportUnavailableSourcesForAModuleSubcommand(@TempDir Path project) throws IOException {
    configure(invalidCoordinate());

    Run result = run("apply", "init", "--project-path", project.toString());

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.err()).startsWith(DIAGNOSTIC_PREFIX).contains(HINT);
    try (Stream<Path> files = Files.list(project)) {
      assertThat(files).isEmpty();
    }
  }

  @Test
  void shouldKeepTheVersion() throws IOException {
    configure(invalidCoordinate());

    Run result = run("--version");

    assertThat(result.exitCode()).isZero();
    assertThat(result.out()).contains("Seed4J CLI v");
  }

  @Test
  void shouldExplainUnavailableModuleCommandsInHelp() throws IOException {
    configure(invalidCoordinate());

    Run result = run("--help");

    assertThat(result.exitCode()).isZero();
    assertThat(result.out())
      .contains("Module commands (list, apply, apply-set, history, completion) are unavailable:")
      .contains(DIAGNOSTIC_PREFIX)
      .contains(HINT);
  }

  @Test
  void shouldReportAnInvalidSourceEntry() throws IOException {
    configure(
      """
        sources:
          - coordinate: 'a:b:1'
            path: /x
      """
    );

    Run result = run("list");

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.err()).contains("Source 1 must declare either a coordinate or a path");
  }

  @Test
  void shouldReportAMissingPathSource() throws IOException {
    configure(
      """
        sources:
          - path: /does/not/exist
      """
    );

    Run result = run("list");

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.err()).startsWith(DIAGNOSTIC_PREFIX).contains("/does/not/exist");
  }

  @Test
  void shouldReportAnUnbindableSourcesResolution() throws IOException {
    configure(
      """
        sources-from-classpath: true
        sources-resolution:
          snapshots-refresh: soon
      """
    );

    Run result = run("list");

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.err()).contains("seed4j.sources-resolution.snapshots-refresh").doesNotContain("at org.springframework");
  }

  @Test
  void shouldReportAnInvalidHiddenResourceByItsKey() throws IOException {
    configure(
      """
        sources-from-classpath: true
        hidden-resources:
          slugs:
            - Not A Slug
      """
    );

    Run result = run("list");

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.err()).contains("seed4j.hidden-resources").doesNotContain(DIAGNOSTIC_PREFIX).doesNotContain("at org.springframework");
  }

  @Test
  void shouldListModuleCommandsWhenSourcesAreAvailable() throws IOException {
    configure("  sources-from-classpath: true\n");

    Run result = run("--help");

    assertThat(result.exitCode()).isZero();
    assertThat(result.out()).containsPattern("(?m)^  list\\b").containsPattern("(?m)^  apply\\b").doesNotContain("unavailable");
  }

  private static String invalidCoordinate() {
    return """
      sources:
        - coordinate: not-a-coordinate
    """;
  }

  private void configure(String seed4jProperties) throws IOException {
    Path config = home.resolve(".config/seed4j-cli/config.yml");
    Files.createDirectories(config.getParent());
    Files.writeString(config, "logging:\n  level:\n    root: error\nseed4j:\n" + seed4jProperties);
  }

  private Run run(String... arguments) {
    try (SystemOutputCaptor output = new SystemOutputCaptor()) {
      int exitCode = new SpringBootLocalCliRunner(Seed4JCliApp.class, new Seed4JCliHome(home)).run(new Seed4JCliArguments(arguments));

      return new Run(exitCode, output.getStandardOutput(), output.getStandardError());
    }
  }

  private record Run(int exitCode, String out, String err) {}
}
