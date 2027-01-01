package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.engine.history.ProjectHistorySummary;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import org.springframework.stereotype.Component;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;

@Component
class HistoryCommand implements Seed4JModuleCommand, Callable<Integer> {

  private final LazySeed4JEngine engine;
  private CommandSpec commandSpec;

  public HistoryCommand(LazySeed4JEngine engine) {
    this.engine = engine;
  }

  @Override
  public CommandSpec spec() {
    commandSpec = CommandSpec.wrapWithoutInspection(this).name(name()).mixinStandardHelpOptions(true);
    commandSpec.usageMessage().description("Show the modules applied to a project");
    commandSpec.addOption(new ProjectPathOptionSpecFactory().create());

    return commandSpec;
  }

  @Override
  public String name() {
    return "history";
  }

  @Override
  public Integer call() {
    String projectPathOption = commandSpec.findOption(ProjectPathOptionSpecFactory.OPTION_NAME).getValue();
    Path projectPath = Path.of(projectPathOption).toAbsolutePath();
    if (!Files.isDirectory(projectPath)) {
      commandSpec
        .commandLine()
        .getErr()
        .println("Project path is not a directory: " + projectPath);
      return ExitCode.USAGE;
    }

    ProjectHistorySummary history = engine.engine().history(projectPath.toString());
    if (history.modules().isEmpty()) {
      System.out.println("No Seed4J module applied to " + projectPath + ".");
      return ExitCode.OK;
    }

    print(history);
    return ExitCode.OK;
  }

  private static void print(ProjectHistorySummary history) {
    System.out.println("Applied modules");
    history.modules().forEach(module -> System.out.println("  " + module));
    System.out.println("Properties");
    new TreeMap<>(history.properties()).forEach((key, value) -> System.out.println("  " + key + ": " + value));
  }
}
