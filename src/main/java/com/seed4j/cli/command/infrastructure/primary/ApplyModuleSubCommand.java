package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.history.infrastructure.primary.JavaProjectHistories;
import com.seed4j.history.infrastructure.primary.ProjectHistorySummary;
import com.seed4j.module.application.Seed4JModulesApplicationService;
import com.seed4j.module.domain.Seed4JModuleToApply;
import com.seed4j.module.domain.properties.Seed4JModuleProperties;
import com.seed4j.module.domain.properties.Seed4JPropertyKey;
import com.seed4j.module.domain.resource.Seed4JModulePropertyDefinition;
import com.seed4j.module.domain.resource.Seed4JModuleResource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.MissingParameterException;
import picocli.CommandLine.Model.ArgSpec;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Model.OptionSpec;

class ApplyModuleSubCommand implements Callable<Integer> {

  private static final String PROJECT_PATH_OPTION = ApplyModuleCommandSpecFactory.PROJECT_PATH_OPTION;
  private static final String COMMIT_OPTION = ApplyModuleCommandSpecFactory.COMMIT_OPTION;
  private static final String PLAN_OPTION = ApplyModuleCommandSpecFactory.PLAN_OPTION;
  private static final String JSON_OPTION = JsonOutputOptionSpecFactory.OPTION_NAME;
  private final Seed4JModulesApplicationService modules;
  private final Seed4JModuleResource module;
  private final CommandSpec commandSpec;
  private final JavaProjectHistories projects;

  public ApplyModuleSubCommand(Seed4JModulesApplicationService modules, Seed4JModuleResource module, JavaProjectHistories projects) {
    this.modules = modules;
    this.module = module;
    this.projects = projects;
    this.commandSpec = new ApplyModuleCommandSpecFactory().create(this, module);
  }

  static String toDashedFormat(Seed4JPropertyKey key) {
    return ModulePropertyOptionSpecFactory.toDashedFormat(key);
  }

  public CommandSpec commandSpec() {
    return commandSpec;
  }

  @Override
  public Integer call() {
    if (outputFormat().json() && executionMode() == ApplyModuleExecutionMode.APPLY) {
      return jsonWithoutPlan();
    }

    String projectPath = projectPath();
    ProjectHistorySummary history = projects.get(projectPath);
    return executionMode() == ApplyModuleExecutionMode.PLAN ? plan(projectPath, history) : apply(projectPath, history);
  }

  private Integer plan(String projectPath, ProjectHistorySummary history) {
    ResolvedModuleParameters resolvedParameters = new ApplyModuleParameterResolver().resolve(
      module.propertiesDefinition(),
      parametersFromOptions(),
      history.properties()
    );
    System.out.print(planOutput(projectPath, dependencyPlan(history), resolvedParameters));
    return ExitCode.OK;
  }

  private String planOutput(String projectPath, ApplyModuleDependencyPlan dependencyPlan, ResolvedModuleParameters parameters) {
    if (outputFormat().json()) {
      return new ApplyModulePlanJsonRenderer().render(module.slug().get(), projectPath, dependencyPlan, parameters);
    }

    return new ApplyModulePlanRenderer().render(module.slug().get(), projectPath, dependencyPlan, parameters);
  }

  private ApplyModuleDependencyPlan dependencyPlan(ProjectHistorySummary history) {
    return new ApplyModuleDependencyPlanner().plan(module, modules, history);
  }

  private Integer apply(String projectPath, ProjectHistorySummary history) {
    ApplyModuleDependencyPlan dependencyPlan = dependencyPlan(history);
    if (dependencyPlan.notReady()) {
      return missingDependencies(dependencyPlan);
    }

    Map<String, Object> mergedParameters = new HashMap<>(history.properties());
    mergedParameters.putAll(parametersFromOptions());
    validateRequiredOptions(mergedParameters);
    applyModule(projectPath, mergedParameters);
    return ExitCode.OK;
  }

  private Integer missingDependencies(ApplyModuleDependencyPlan dependencyPlan) {
    System.err.print(new MissingApplyModuleDependenciesRenderer().render(module.slug().get(), dependencyPlan));
    return ExitCode.USAGE;
  }

  private void applyModule(String projectPath, Map<String, Object> parameters) {
    Seed4JModuleProperties properties = new Seed4JModuleProperties(projectPath, commitEnabled(), parameters);
    modules.apply(new Seed4JModuleToApply(module.slug(), properties));
  }

  private Integer jsonWithoutPlan() {
    System.err.print(
      "--json is only supported with --plan. Run `seed4j apply %s --plan --json` to inspect the plan as JSON.%nNo changes were applied.%n".formatted(
        module.slug().get()
      )
    );
    return ExitCode.USAGE;
  }

  private CommandOutputFormat outputFormat() {
    return CommandOutputFormat.from(commandSpec.findOption(JSON_OPTION).getValue());
  }

  private ApplyModuleExecutionMode executionMode() {
    Boolean plan = commandSpec.findOption(PLAN_OPTION).getValue();

    if (Boolean.TRUE.equals(plan)) {
      return ApplyModuleExecutionMode.PLAN;
    }

    return ApplyModuleExecutionMode.APPLY;
  }

  private String projectPath() {
    return commandSpec.findOption(PROJECT_PATH_OPTION).getValue();
  }

  private boolean commitEnabled() {
    Boolean commit = commandSpec.findOption(COMMIT_OPTION).getValue();

    return commit == null || commit;
  }

  private Map<String, Object> parametersFromOptions() {
    return module
      .propertiesDefinition()
      .stream()
      .filter(property -> optionValue(property) != null)
      .collect(Collectors.toMap(property -> property.key().get(), this::optionValue));
  }

  private Object optionValue(Seed4JModulePropertyDefinition property) {
    return commandSpec.findOption(toDashedFormat(property.key())).getValue();
  }

  private void validateRequiredOptions(Map<String, Object> moduleParameters) {
    List<OptionSpec> missingOptions = module
      .propertiesDefinition()
      .stream()
      .filter(Seed4JModulePropertyDefinition::isMandatory)
      .filter(property -> !moduleParameters.containsKey(property.key().get()))
      .map(property -> commandSpec.findOption(toDashedFormat(property.key())))
      .toList();

    if (!missingOptions.isEmpty()) {
      String missingOptionsDescription = missingOptions
        .stream()
        .map(option -> "'%s=%s'".formatted(option.longestName(), option.paramLabel()))
        .collect(Collectors.joining(", "));

      throw new MissingParameterException(
        commandSpec.commandLine(),
        missingOptions.stream().map(ArgSpec.class::cast).toList(),
        "Missing required options: %s".formatted(missingOptionsDescription)
      );
    }
  }
}
