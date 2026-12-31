package com.seed4j.cli.command.infrastructure.primary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.seed4j.cli.UnitTest;
import com.seed4j.cli.command.application.AgentSkillInstallApplicationService;
import com.seed4j.cli.command.domain.AgentSkillDiscoveryConvention;
import com.seed4j.cli.command.domain.AgentSkillInstallationException;
import com.seed4j.cli.command.domain.AgentSkillInstallationPath;
import com.seed4j.cli.command.domain.AgentSkillInstallationRequest;
import com.seed4j.cli.command.domain.AgentSkillInstallationResult;
import com.seed4j.cli.command.domain.AgentSkillInstallationScope;
import com.seed4j.cli.command.domain.AgentSkillInstallationStatus;
import com.seed4j.cli.command.domain.AgentSkillInstaller;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import picocli.CommandLine;

@ExtendWith(OutputCaptureExtension.class)
@UnitTest
class AgentSkillInstallationCommandsTest {

  @Test
  void shouldInstallSkillLocallyByDefault(@TempDir Path workingDirectory, CapturedOutput output) {
    Path installationPath = workingDirectory.resolve(".agents/skills/seed4j-cli").toAbsolutePath().normalize();
    CommandScenario scenario = commandScenario(installationPath, AgentSkillInstallationStatus.INSTALLED);

    int exitCode = scenario.commandLine().execute("skill", "install");

    assertThat(exitCode).isZero();
    assertThat(scenario.installer().request()).isEqualTo(
      new AgentSkillInstallationRequest(AgentSkillInstallationScope.LOCAL, AgentSkillDiscoveryConvention.STANDARD)
    );
    assertThat(output.getOut()).isEqualTo("Installed Seed4J CLI skill at %s.%n".formatted(installationPath));
    assertThat(output.getErr()).isEmpty();
  }

  private static CommandScenario commandScenario(Path installationPath, AgentSkillInstallationStatus status) {
    RecordingAgentSkillInstaller installer = new RecordingAgentSkillInstaller(installationPath, status);
    AgentSkillInstallApplicationService applicationService = new AgentSkillInstallApplicationService(installer);
    return new CommandScenario(installer, commandLine(applicationService));
  }

  @Test
  void shouldReportAnIdenticalReinstallationAsUpdated(@TempDir Path workingDirectory, CapturedOutput output) {
    Path installationPath = workingDirectory.resolve(".agents/skills/seed4j-cli").toAbsolutePath().normalize();
    CommandScenario scenario = commandScenario(installationPath, AgentSkillInstallationStatus.UPDATED);

    int exitCode = scenario.commandLine().execute("skill", "install");

    assertThat(exitCode).isZero();
    assertThat(output.getOut()).isEqualTo("Updated Seed4J CLI skill at %s.%n".formatted(installationPath));
    assertThat(output.getOut()).doesNotContain("unchanged");
    assertThat(output.getErr()).isEmpty();
  }

  @Test
  void shouldMapTheGlobalOptionToTheExplicitUserScope(@TempDir Path userHome, CapturedOutput output) {
    Path installationPath = userHome.resolve(".agents/skills/seed4j-cli").toAbsolutePath().normalize();
    CommandScenario scenario = commandScenario(installationPath, AgentSkillInstallationStatus.INSTALLED);

    int exitCode = scenario.commandLine().execute("skill", "install", "--global");

    assertThat(exitCode).isZero();
    assertThat(scenario.installer().request()).isEqualTo(
      new AgentSkillInstallationRequest(AgentSkillInstallationScope.GLOBAL, AgentSkillDiscoveryConvention.STANDARD)
    );
    assertThat(output.getOut()).isEqualTo("Installed Seed4J CLI skill at %s.%n".formatted(installationPath));
    assertThat(output.getErr()).isEmpty();
  }

  @Test
  void shouldSelectClaudeCodeAtUserScopeWhenBothOptionsAreGiven(@TempDir Path userHome, CapturedOutput output) {
    Path installationPath = userHome.resolve(".claude/skills/seed4j-cli").toAbsolutePath().normalize();
    CommandScenario scenario = commandScenario(installationPath, AgentSkillInstallationStatus.INSTALLED);

    int exitCode = scenario.commandLine().execute("skill", "install", "--claude", "--global");

    assertThat(exitCode).isZero();
    assertThat(scenario.installer().request()).isEqualTo(
      new AgentSkillInstallationRequest(AgentSkillInstallationScope.GLOBAL, AgentSkillDiscoveryConvention.CLAUDE_CODE)
    );
    assertThat(output.getOut()).isEqualTo("Installed Seed4J CLI skill at %s.%n".formatted(installationPath));
    assertThat(output.getErr()).isEmpty();
  }

  @Test
  void shouldReportInstallationFailureWithoutPrintingSuccess(CapturedOutput output) {
    AgentSkillInstallApplicationService applicationService = new AgentSkillInstallApplicationService(request -> {
      throw new AgentSkillInstallationException("Could not stage the bundled Seed4J CLI skill.", new java.io.IOException());
    });
    CommandLine commandLine = commandLine(applicationService);

    int exitCode = commandLine.execute("skill", "install");

    assertThat(exitCode).isEqualTo(1);
    assertThat(output.getOut()).isEmpty();
    assertThat(output.getErr()).isEqualTo("Could not stage the bundled Seed4J CLI skill.%n".formatted());
  }

  @Test
  void shouldDescribeTheDefaultAndHowToSelectClaudeCodeAtEitherScopeInHelp(CapturedOutput output) {
    AgentSkillInstallApplicationService applicationService = new AgentSkillInstallApplicationService(request -> {
      throw new AssertionError("Help must not attempt installation");
    });
    CommandLine commandLine = commandLine(applicationService);

    int exitCode = commandLine.execute("skill", "install", "--help");

    assertThat(exitCode).isZero();
    assertThat(output.getOut().replaceAll("\\s+", " "))
      .contains("Install the bundled Seed4J CLI agent skill locally by default in .agents/skills")
      .contains("--claude")
      .contains("Install in .claude/skills for Claude Code. Combine with --global")
      .contains("Install for the current user instead of the local working directory");
    assertThat(output.getErr()).isEmpty();
  }

  private static CommandLine commandLine(AgentSkillInstallApplicationService applicationService) {
    SkillCommand skillCommand = new SkillCommand(new SkillInstallCommand(applicationService));
    Seed4JVersionProvider versionProvider = new Seed4JVersionProvider(
      "1",
      "2",
      "3",
      new com.seed4j.cli.command.application.DistributionMetadataApplicationService(
        com.seed4j.cli.command.domain.distribution.DistributionMetadata::stable
      )
    );
    Seed4JCommandsFactory factory = new Seed4JCommandsFactory(
      List.of(skillCommand),
      versionProvider,
      new com.seed4j.cli.command.application.DistributionMetadataApplicationService(
        com.seed4j.cli.command.domain.distribution.DistributionMetadata::stable
      ),
      mock(LazySeed4JEngine.class)
    );
    return new CommandLine(factory.buildCommandSpec());
  }

  private record CommandScenario(RecordingAgentSkillInstaller installer, CommandLine commandLine) {}

  private static final class RecordingAgentSkillInstaller implements AgentSkillInstaller {

    private final Path installationPath;
    private final AgentSkillInstallationStatus status;
    private Optional<AgentSkillInstallationRequest> requestedInstallation = Optional.empty();

    private RecordingAgentSkillInstaller(Path installationPath, AgentSkillInstallationStatus status) {
      this.installationPath = installationPath;
      this.status = status;
    }

    @Override
    public AgentSkillInstallationResult install(AgentSkillInstallationRequest request) {
      requestedInstallation = Optional.of(request);
      return new AgentSkillInstallationResult(status, new AgentSkillInstallationPath(installationPath));
    }

    private AgentSkillInstallationRequest request() {
      return requestedInstallation.orElseThrow();
    }
  }
}
