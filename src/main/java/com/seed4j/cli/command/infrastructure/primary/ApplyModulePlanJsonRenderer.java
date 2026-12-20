package com.seed4j.cli.command.infrastructure.primary;

import java.util.List;
import java.util.Optional;

class ApplyModulePlanJsonRenderer {

  String render(String moduleSlug, String projectPath, ApplyModuleDependencyPlan dependencyPlan, ResolvedModuleParameters parameters) {
    return JsonOutputWriter.write(
      new ApplyModulePlanJson(
        JsonOutputWriter.SCHEMA_VERSION,
        moduleSlug,
        projectPath,
        dependencyPlan.ready() && parameters.complete(),
        dependencyPlan.lines().stream().map(ApplyModulePlanJsonRenderer::dependencyJson).toList(),
        parameters.parameters().stream().map(ApplyModulePlanJsonRenderer::parameterJson).toList(),
        parameters.missingRequiredParameters().stream().map(ApplyModulePlanJsonRenderer::missingParameterJson).toList()
      )
    );
  }

  private static DependencyJson dependencyJson(ApplyModuleDependencyPlanLine line) {
    return new DependencyJson(line.type(), line.slug(), line.status().code(), line.status().provider(), line.status().candidates());
  }

  private static ParameterJson parameterJson(ResolvedModuleParameter parameter) {
    return new ParameterJson(parameter.name(), parameter.value(), parameter.source().code(), parameter.cliOption());
  }

  private static MissingParameterJson missingParameterJson(MissingRequiredModuleParameter parameter) {
    return new MissingParameterJson(parameter.name(), parameter.cliOption());
  }

  record ApplyModulePlanJson(
    int schemaVersion,
    String module,
    String projectPath,
    boolean ready,
    List<DependencyJson> dependencies,
    List<ParameterJson> parameters,
    List<MissingParameterJson> missingRequiredParameters
  ) {}

  record DependencyJson(String type, String slug, String status, Optional<String> provider, List<String> candidates) {}

  record ParameterJson(String key, Object value, String source, String cliOption) {}

  record MissingParameterJson(String key, String cliOption) {}
}
