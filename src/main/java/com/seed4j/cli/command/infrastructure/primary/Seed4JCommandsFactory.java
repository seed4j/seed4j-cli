package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.command.application.DistributionMetadataApplicationService;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JSourcesUnavailableException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Model.OptionSpec;

@Component
class Seed4JCommandsFactory {

  private static final Set<String> VERSION_OPTIONS = Set.of("-V", "--version");
  private static final List<String> MODULE_COMMANDS = List.of("list", "apply", "apply-set", "history", "completion");

  private final List<Seed4JCommand> seed4JCommands;
  private final Seed4JVersionProvider versionProvider;
  private final DistributionMetadataApplicationService distribution;
  private final LazySeed4JEngine engine;

  public Seed4JCommandsFactory(
    List<Seed4JCommand> seed4JCommands,
    Seed4JVersionProvider versionProvider,
    DistributionMetadataApplicationService distribution,
    LazySeed4JEngine engine
  ) {
    this.seed4JCommands = seed4JCommands;
    this.versionProvider = versionProvider;
    this.distribution = distribution;
    this.engine = engine;
  }

  public CommandSpec buildCommandSpec(String... arguments) {
    CommandSpec spec = CommandSpec.create().name("seed4j").mixinStandardHelpOptions(true).versionProvider(versionProvider);
    spec.addOption(
      OptionSpec.builder("--debug")
        .description("Show Spring Boot startup diagnostics (debug logs and auto-configuration report).")
        .type(Boolean.class)
        .defaultValue("false")
        .build()
    );

    spec.usageMessage().description(description()).headerHeading("%n").commandListHeading("%nCommands:%n");

    if (!needsModules(List.of(arguments))) {
      catalogFreeCommands().forEach(command -> addCommand(spec, command));
      return spec;
    }

    Optional<Seed4JSourcesUnavailableException> unavailability = engine.unavailability();
    unavailability.ifPresentOrElse(
      cause -> addCommandsWithoutModules(spec, cause),
      () -> seed4JCommands.forEach(command -> addCommand(spec, command))
    );

    return spec;
  }

  private boolean needsModules(List<String> arguments) {
    Optional<String> command = arguments
      .stream()
      .filter(argument -> !argument.startsWith("-"))
      .findFirst();
    if (command.isPresent()) {
      return catalogFreeCommands().noneMatch(catalogFree -> catalogFree.name().equals(command.orElseThrow()));
    }

    return arguments.stream().noneMatch(VERSION_OPTIONS::contains);
  }

  private Stream<Seed4JCommand> catalogFreeCommands() {
    return seed4JCommands.stream().filter(command -> !(command instanceof Seed4JModuleCommand));
  }

  private void addCommandsWithoutModules(CommandSpec spec, Seed4JSourcesUnavailableException cause) {
    catalogFreeCommands().forEach(command -> addCommand(spec, command));
    MODULE_COMMANDS.forEach(name -> addCommand(spec, new UnavailableModuleCommand(name, cause)));
    spec
      .usageMessage()
      .footerHeading("%n")
      .footer("Module commands (%s) are unavailable:".formatted(String.join(", ", MODULE_COMMANDS)), cause.getMessage());
  }

  private static void addCommand(CommandSpec spec, Seed4JCommand command) {
    spec.addSubcommand(command.name(), command.spec());
  }

  private String description() {
    if (!distribution.metadata().identity().channel().experimental()) {
      return "Seed4J CLI";
    }

    return """
    Seed4J CLI
    WARNING: EXPERIMENTAL distribution; tracks Seed4J main through an unofficial snapshot that can expire.
    Restore stable use with: npm install -g seed4j-cli@latest""";
  }
}
