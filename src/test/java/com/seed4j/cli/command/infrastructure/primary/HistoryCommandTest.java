package com.seed4j.cli.command.infrastructure.primary;

import static com.seed4j.cli.command.infrastructure.primary.CliFixture.commandLine;
import static com.seed4j.cli.command.infrastructure.primary.CliFixture.setupProjectTestFolder;
import static org.assertj.core.api.Assertions.assertThat;

import com.seed4j.cli.IntegrationTest;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import picocli.CommandLine;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class HistoryCommandTest {

  @Autowired
  private LazySeed4JEngine modules;

  @Test
  void shouldShowTheAppliedModulesAndProperties(CapturedOutput output) throws IOException {
    Path projectPath = setupProjectTestFolder();
    commandLine(modules).execute(
      "apply",
      "init",
      "--project-path",
      projectPath.toString(),
      "--base-name",
      "sampleApplication",
      "--project-name",
      "Sample Application",
      "--node-package-manager",
      "npm",
      "--no-commit"
    );
    int historyStart = output.getOut().length();

    int exitCode = commandLine(modules).execute("history", "--project-path", projectPath.toString());

    assertThat(exitCode).isZero();
    List<String> lines = output.getOut().substring(historyStart).lines().toList();
    assertThat(lines).containsSubsequence("Applied modules", "  init", "Properties", "  baseName: sampleApplication");
    List<String> properties = lines.subList(lines.indexOf("Properties") + 1, lines.size());
    assertThat(properties).isSorted().contains("  projectName: Sample Application");
  }

  @Test
  void shouldTellWhenNoModuleWasApplied(@TempDir Path projectPath, CapturedOutput output) throws IOException {
    int exitCode = commandLine(modules).execute("history", "--project-path", projectPath.toString());

    assertThat(exitCode).isZero();
    assertThat(output.getOut()).isEqualTo("No Seed4J module applied to " + projectPath.toAbsolutePath() + "." + System.lineSeparator());
    try (Stream<Path> files = Files.list(projectPath)) {
      assertThat(files).isEmpty();
    }
  }

  @Test
  void shouldRejectANonDirectoryPath(@TempDir Path directory) throws IOException {
    Path file = Files.writeString(directory.resolve("file.txt"), "content");
    StringWriter errors = new StringWriter();
    CommandLine commandLine = commandLine(modules);
    commandLine.setErr(new PrintWriter(errors, true));

    int exitCode = commandLine.execute("history", "--project-path", file.toString());

    assertThat(exitCode).isEqualTo(2);
    assertThat(errors).hasToString("Project path is not a directory: " + file.toAbsolutePath() + System.lineSeparator());
  }

  @Test
  void shouldDescribeTheHistoryCommand() {
    HistoryCommand command = new HistoryCommand(modules);

    assertThat(command.name()).isEqualTo("history");
    assertThat(command.spec().usageMessage().description()).containsExactly("Show the modules applied to a project");
  }
}
