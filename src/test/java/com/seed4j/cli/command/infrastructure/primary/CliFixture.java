package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.command.application.BashCompletionInstallApplicationService;
import com.seed4j.cli.command.application.DistributionMetadataApplicationService;
import com.seed4j.cli.command.application.ModuleSetExecutionApplicationService;
import com.seed4j.cli.command.application.ModuleSetPlanningApplicationService;
import com.seed4j.cli.command.domain.distribution.DistributionIdentity;
import com.seed4j.cli.command.domain.distribution.DistributionMetadata;
import com.seed4j.cli.command.domain.distribution.DistributionModuleSlug;
import com.seed4j.cli.command.domain.distribution.ReleaseChannel;
import com.seed4j.cli.command.domain.distribution.Seed4JDependencyCoordinate;
import com.seed4j.cli.command.domain.distribution.Seed4JModuleAvailability;
import com.seed4j.cli.command.domain.distribution.Seed4JUpstreamCommit;
import com.seed4j.cli.command.infrastructure.secondary.EngineModuleSetPlanningHistoryReader;
import com.seed4j.cli.command.infrastructure.secondary.JGitModuleSetGitStateReader;
import com.seed4j.cli.command.infrastructure.secondary.NioModuleSetProjectPathValidator;
import com.seed4j.cli.command.infrastructure.secondary.Seed4JModuleSetCatalog;
import com.seed4j.cli.command.infrastructure.secondary.Seed4JModuleSetModuleApplier;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.test.GitTestUtil;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import picocli.CommandLine;
import tools.jackson.databind.json.JsonMapper;

class CliFixture {

  private static final Path HISTORY_FILE = Path.of(".seed4j", "modules", "history.json");
  private static final String EMPTY_HISTORY = """
  {
    "actions": []
  }
  """;

  static Path setupProjectTestFolder() throws IOException {
    Path projectPath = setupEmptyProjectTestFolder();
    loadGitConfig(projectPath);

    return projectPath;
  }

  static Path setupEmptyProjectTestFolder() throws IOException {
    Path projectPath = Files.createTempDirectory("seed4j-cli-");
    setupSeed4JHistory(projectPath);

    return projectPath;
  }

  private static void setupSeed4JHistory(Path projectPath) throws IOException {
    Path historyFile = projectPath.resolve(HISTORY_FILE);
    Files.createDirectories(historyFile.getParent());
    Files.writeString(historyFile, EMPTY_HISTORY);
  }

  static void recordHistoryAction(Path projectPath, String module, Map<String, Object> parameters) throws IOException {
    Map<String, Object> action = new LinkedHashMap<>();
    action.put("module", module);
    action.put("date", "1970-01-01T00:00:00Z");
    action.put("properties", parameters);
    Files.writeString(
      projectPath.resolve(HISTORY_FILE),
      JsonMapper.builder()
        .build()
        .writeValueAsString(Map.of("actions", List.of(action)))
    );
  }

  static Map<Path, String> projectFiles(Path projectPath) throws IOException {
    Map<Path, String> files = new TreeMap<>();
    try (Stream<Path> paths = Files.walk(projectPath)) {
      for (Path path : paths
        .filter(Files::isRegularFile)
        .filter(path -> !path.startsWith(projectPath.resolve(".git")))
        .toList()) {
        files.put(projectPath.relativize(path), HexFormat.of().formatHex(Files.readAllBytes(path)));
      }
    }
    return files;
  }

  static void loadGitConfig(Path project) {
    GitTestUtil.execute(project, "init");
    GitTestUtil.execute(project, "config", "init.defaultBranch", "main");
    GitTestUtil.execute(project, "config", "user.email", "\"test@seed4j.com\"");
    GitTestUtil.execute(project, "config", "user.name", "\"Test\"");
  }

  static CommandLine commandLine(LazySeed4JEngine modules) {
    return commandLine(modules, "1", "2");
  }

  static CommandLine commandLine(LazySeed4JEngine modules, String projectCliVersion, String projectSeed4JVersion) {
    return commandLine(
      modules,
      projectCliVersion,
      projectSeed4JVersion,
      new BashCompletionInstallApplicationService(script ->
        new com.seed4j.cli.command.domain.BashCompletionInstallationResult(
          new com.seed4j.cli.command.domain.BashCompletionInstallationPath(
            Path.of(System.getProperty("user.home")).resolve(".local/share/bash-completion/completions/seed4j")
          )
        )
      ),
      DistributionMetadata.stable()
    );
  }

  static CommandLine experimentalCommandLine(LazySeed4JEngine modules) {
    return commandLine(
      modules,
      "3.0.0-experimental.1",
      "2.2.1-main.20260907.055800-SNAPSHOT",
      new BashCompletionInstallApplicationService(script ->
        new com.seed4j.cli.command.domain.BashCompletionInstallationResult(
          new com.seed4j.cli.command.domain.BashCompletionInstallationPath(
            Path.of(System.getProperty("user.home")).resolve(".local/share/bash-completion/completions/seed4j")
          )
        )
      ),
      experimentalMetadata()
    );
  }

  private static DistributionMetadata experimentalMetadata() {
    return new DistributionMetadata(
      new DistributionIdentity(
        ReleaseChannel.EXPERIMENTAL,
        Seed4JDependencyCoordinate.versioned("io.github.renanfranca", "seed4j-engine", "2.2.1-main.20260907.055800.0123456789ab-SNAPSHOT"),
        Optional.of(new Seed4JUpstreamCommit("0123456789abcdef0123456789abcdef01234567"))
      ),
      new Seed4JModuleAvailability(Set.of(new DistributionModuleSlug("seed4j-extension")))
    );
  }

  static CommandLine commandLine(
    LazySeed4JEngine modules,
    BashCompletionInstallApplicationService bashCompletionInstallApplicationService
  ) {
    return commandLine(modules, "1", "2", bashCompletionInstallApplicationService, DistributionMetadata.stable());
  }

  private static CommandLine commandLine(
    LazySeed4JEngine modules,
    String projectCliVersion,
    String projectSeed4JVersion,
    BashCompletionInstallApplicationService bashCompletionInstallApplicationService,
    DistributionMetadata distributionMetadata
  ) {
    DistributionMetadataApplicationService distribution = new DistributionMetadataApplicationService(() -> distributionMetadata);
    ListModulesCommand listModulesCommand = new ListModulesCommand(modules, distribution);
    ApplyModuleSubCommandsFactory subCommandsFactory = new ApplyModuleSubCommandsFactory(modules);
    ApplyModuleCommand applyModuleCommand = new ApplyModuleCommand(modules, subCommandsFactory, distribution);
    ModuleSetPlanningApplicationService moduleSetPlanningApplicationService = new ModuleSetPlanningApplicationService(
      new Seed4JModuleSetCatalog(modules, () -> distributionMetadata),
      new EngineModuleSetPlanningHistoryReader(modules),
      new NioModuleSetProjectPathValidator(),
      new JGitModuleSetGitStateReader(),
      distribution
    );
    ApplyModuleSetCommand applyModuleSetCommand = new ApplyModuleSetCommand(
      moduleSetPlanningApplicationService,
      new ModuleSetExecutionApplicationService(new Seed4JModuleSetModuleApplier(modules))
    );
    CompletionCommand completionCommand = new CompletionCommand(new BashCompletionCommand(bashCompletionInstallApplicationService));
    Seed4JVersionProvider versionProvider = new Seed4JVersionProvider(projectCliVersion, projectSeed4JVersion, "3", distribution);

    Seed4JCommandsFactory seed4JCommandsFactory = new Seed4JCommandsFactory(
      List.of(
        listModulesCommand,
        applyModuleCommand,
        applyModuleSetCommand,
        new HistoryCommand(modules),
        new ExtensionCommand(),
        completionCommand
      ),
      versionProvider,
      distribution,
      modules
    );

    CommandLine commandLine = new CommandLine(seed4JCommandsFactory.buildCommandSpec());
    commandLine.setOut(new PrintWriter(System.out, true));
    commandLine.setErr(new PrintWriter(System.err, true));
    return commandLine;
  }
}
